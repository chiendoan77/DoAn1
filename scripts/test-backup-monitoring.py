"""Isolated smoke test. Requires the packaged backup-service JAR and local Docker images."""
import json
import re
import subprocess
import tempfile
import time
import uuid
from datetime import datetime, timezone, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "docker/prometheus"
PROM = "prom/prometheus:v2.55.1"
MANAGER = "prom/alertmanager:v0.28.1"
WORKER = "doan1-backup-service:latest"
SINK = "python:3.12-alpine"
RECEIVER = """
import json
from http.server import BaseHTTPRequestHandler, HTTPServer
class Sink(BaseHTTPRequestHandler):
    def do_POST(self):
        payload=json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        for a in payload['alerts']:
            print(a['labels']['alertname'],a['status'],a['labels'].get('task','-'),flush=True)
        self.send_response(200)
        self.end_headers()
    def log_message(self,*args): pass
HTTPServer(('0.0.0.0',8080),Sink).serve_forever()
"""
ROUTE = """
route:
  receiver: mock
  group_by: [alertname, job, instance, task]
  group_wait: 1s
  group_interval: 2s
  repeat_interval: 5m
receivers:
  - name: mock
    webhook_configs:
      - url: http://sink:8080/alerts
        send_resolved: true
"""


def docker(*args):
    return subprocess.check_output(["docker", *args], text=True, timeout=80).strip()


def wait_for(check, description, seconds=45):
    until = time.monotonic() + seconds
    while time.monotonic() < until:
        if check():
            print("PASS", description, flush=True)
            return
        time.sleep(1)
    raise RuntimeError(description)


def run(folder):
    jar, = (ROOT / "back-end/backup-service/target").glob("backup-service-*.jar")
    key = folder / "PublicKey.java"
    key.write_text("""class PublicKey {public static void main(String[] args) throws Exception{
        var generator=java.security.KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        System.out.print(java.util.Base64.getEncoder().encodeToString(generator.generateKeyPair().getPublic().getEncoded()));
    }}""", encoding="utf-8")
    public = subprocess.check_output(["java", str(key)], text=True).strip()
    print(docker("run", "--rm", "--pull=never", "--network=none", "--entrypoint=/bin/promtool",
                 "-v", f"{CONFIG}:/config:ro", PROM, "check", "config", "/config/prometheus.yml"))
    # Keep the production scrape target and rule expressions. Only accelerate evaluation and waits.
    config = (CONFIG / "prometheus.yml").read_text(encoding="utf-8")
    config = config.split("  - job_name: api-gateway")[0].replace("15s", "1s")
    config += "\nalerting:\n  alertmanagers:\n    - static_configs:\n        - targets: ['manager:9093']\n"
    rules = (CONFIG / "backup-rules.yml").read_text(encoding="utf-8")
    (folder / "backup-rules.yml").write_text(re.sub(r"for: [0-9]+[ms]", "for: 4s", rules),encoding="utf-8")
    (folder / "prometheus.yml").write_text(config,encoding="utf-8")
    (folder / "manager.yml").write_text(ROUTE,encoding="utf-8")
    name = "doan1-monitor-" + uuid.uuid4().hex[:12]
    network = docker("network", "create", "--internal", name)
    running = []

    def start(alias, *args):
        cid = docker("run", "-d", "--rm", "--pull=never", "--network", name, "--network-alias", alias, *args)
        running.append(cid)
        return cid

    def worker():
        return start("backup-service","--entrypoint=java","--user=mysql",
                     "-v",f"{jar}:/tmp/worker.jar:ro","-e","JWT_PUBLIC_KEY_BASE64="+public,
                     "-e","BACKUP_STATE_DIR=/tmp/test-state","-e","BACKUP_BINLOG_ARCHIVE_SECONDS=3600",
                     "-e","MYSQL_HOST=missing","-e","MANAGEMENT_TRACING_ENABLED=false",
                     WORKER,"-Xmx256m","-jar","/tmp/worker.jar")

    def ready(cid):
        return "Started BackupServiceApplication" in docker("logs",cid)

    def seed(value):
        # The fixture directory exists only inside the disposable worker.
        file = folder / "status.json"
        file.write_text(json.dumps(value),encoding="utf-8")
        docker("cp",str(file),cid+":/tmp/test-state/status.json")

    def notifications():
        return docker("logs",sink).splitlines()

    def delivered(*expected):
        wait_for(lambda: all(line in notifications() for line in expected),", ".join(expected))

    try:
        sink = start("sink",SINK,"python","-c",RECEIVER)
        start("manager","-v",f"{folder}:/config:ro",MANAGER,
              "--config.file=/config/manager.yml","--cluster.listen-address=")
        cid = worker()
        wait_for(lambda:ready(cid),"isolated Spring worker",60)
        start("prometheus","-v",f"{folder}:/config:ro",PROM,"--config.file=/config/prometheus.yml",
              "--rules.alert.resend-delay=2s")
        delivered("BackupTaskFailed firing archive_binlogs","BackupTaskFailed firing full_backup",
                  "BackupScanStalled firing -","BackupFullMissingOrLate firing -")
        now = datetime.now(timezone.utc)
        sample = {"updatedAt":now.isoformat(),"lastFullBackup":{"createdAt":now.isoformat(),"sizeBytes":1024},
                  "missingBinlogs":["5..5"],"operationStatus":"RUNNING",
                  "operationStartedAt":(now-timedelta(hours=3)).isoformat(),"lastDrill":{"status":"PARTIAL"}}
        seed({**sample,"lastFullBackup":{"createdAt":now.isoformat(),"sizeBytes":10**16}})
        delivered("BackupTaskFailed resolved archive_binlogs","BackupTaskFailed resolved full_backup",
                  "BackupFullMissingOrLate resolved -","BackupBinlogGap firing -",
                  "BackupJobLongRunning firing -","BackupTempSpaceLow firing -","BackupDrillUnverified firing -")
        time.sleep(8)
        if notifications().count("BackupBinlogGap firing -") != 1:
            raise RuntimeError("repeated notification")
        print("PASS one webhook during sustained gap across multiple resends",flush=True)
        seed({**sample,"missingBinlogs":[],"operationStatus":"SUCCEEDED","lastDrill":{
            "status":"PASS","FULL_RESTORE":"PASS","imported":True,"finishedAt":now.isoformat(),
            "verificationLevel":"SNAPSHOT_CONTENT"}})
        delivered("BackupBinlogGap resolved -","BackupJobLongRunning resolved -",
                  "BackupTempSpaceLow resolved -","BackupDrillUnverified resolved -")
        seed({})
        delivered("BackupStateUnavailable firing -")
        seed({"updatedAt":now.isoformat(),"lastFullBackup":sample["lastFullBackup"]})
        delivered("BackupStateUnavailable resolved -")
        docker("stop","--time","2",cid)
        running.remove(cid)
        delivered("BackupWorkerDown firing -")
        cid=worker()
        wait_for(lambda:ready(cid),"replacement worker",60)
        delivered("BackupWorkerDown resolved -")
        print("PASS local receiver only. No external route or primary database.")
    except Exception:
        if running:
            print("Receiver events",docker("logs",running[0]))
        raise
    finally:
        for cid in reversed(running):
            subprocess.run(["docker","stop","--time","2",cid],stdout=subprocess.DEVNULL,timeout=30)
        docker("network","rm",network)


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(prefix="monitor-",dir=ROOT/"back-end/backup-service/target") as temp:
        run(Path(temp))
