"""Run the three packaged services against disposable MySQL and RabbitMQ, without host ports."""
import argparse
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import tempfile
import time
import zipfile


ROOT = Path(__file__).resolve().parents[1]
SERVICES = ("profile", "notification", "review")
MYSQL = "mysql:8.0.46"
RABBIT = "rabbitmq:3.13.7-management-alpine"
JRE = "eclipse-temurin:21-jre-alpine"
JAVA = ("java", "-Xmx192m", "-cp", "/tmp/probe:/tmp/probe/lib/*", "RatingIT")


def run(*cmd, env=None, stdin=None, timeout=180, optional=False):
    result = subprocess.run(cmd, input=stdin, env={**os.environ, **(env or {})},
                            text=True, encoding="utf-8", errors="replace",
                            capture_output=True, timeout=timeout)
    if result.returncode:
        if optional:
            return None
        raise RuntimeError((result.stdout[-1200:] + "\n" + result.stderr[-2400:]).strip())
    return result.stdout.strip()


def build_probe(work):
    lib = work / "lib"
    lib.mkdir()
    apps = {}
    for service in SERVICES:
        module = ROOT / "back-end" / (service + "-service")
        jars = list((module / "target").glob(service + "-service-*.jar"))
        if len(jars) != 1:
            raise RuntimeError(f"Package {service}-service first (mvn -f back-end/pom.xml -DskipTests package)")
        apps[service] = jars[0]
        migrations = module / "src/main/resources/db/migration"
        with zipfile.ZipFile(jars[0]) as jar:
            sql = {Path(n).name: jar.read(n) for n in jar.namelist()
                   if n.startswith("BOOT-INF/classes/db/migration/") and n.endswith(".sql")}
            if not sql or sql != {p.name: p.read_bytes() for p in migrations.glob("*.sql")}:
                raise RuntimeError(f"Rebuild {service}-service, migrations differ from source")
            (work / service).mkdir()
            for name, contents in sql.items():
                (work / service / name).write_bytes(contents)
            if service == "profile":
                for name in jar.namelist():
                    if name.startswith("BOOT-INF/lib/") and name.endswith(".jar"):
                        (lib / Path(name).name).write_bytes(jar.read(name))
    source = ROOT / "scripts/rating-integration/RatingIT.java"
    run("javac", "--release", "21", "-proc:none", "-encoding", "UTF-8",
        "-cp", str(lib / "*"), "-d", str(work), str(source))
    print(run("java", "-cp", os.pathsep.join([str(work), str(lib / "*")]), "RatingIT", "check"), flush=True)
    return apps


class Lab:
    def __init__(self):
        self.name = "doan1-rating-it-" + secrets.token_hex(8)
        self.label = "doan1.rating-it=" + self.name
        self.created = {}
        self.volumes = set()
        self.network = None
        self.docker = ["docker"]
        endpoint = run("docker", "context", "inspect", "--format", "{{.Endpoints.docker.Host}}")
        if not endpoint.startswith(("npipe://", "unix://")):
            raise RuntimeError("A local Docker context is required")
        self.docker += ["--host", endpoint]
        if self.call("info", "--format", "{{.OSType}}") != "linux":
            raise RuntimeError("Start Docker Desktop in Linux container mode")

    def call(self, *args, **kwargs):
        return run(*self.docker, *args, **kwargs)

    def create(self, alias, image, env, *args, entrypoint=None, copy=None):
        options = ["create", "--pull=never", "--network", self.network, "--network-alias", alias,
                   "--name", self.name + "-" + alias, "--label", self.label]
        if entrypoint:
            options += ["--entrypoint", entrypoint]
        for key in env:
            options += ["--env", key]
        cid = self.call(*options, image, *args, env=env)
        if not re.fullmatch("[0-9a-f]{64}", cid):
            raise RuntimeError("Unexpected container ID")
        self.created[alias] = cid
        if copy:
            self.call("cp", str(copy[0]), cid + ":" + copy[1])
        self.call("start", cid)
        self.volumes.update(self.call("inspect", "--format",
                            '{{range .Mounts}}{{if eq .Type "volume"}}{{println .Name}}{{end}}{{end}}', cid).split())

    def execute(self, work, apps):
        for image in (MYSQL, RABBIT, JRE):
            if self.call("image", "inspect", image, optional=True) is None:
                print("Pulling", image, flush=True)
                self.call("pull", image, timeout=420)
        self.network = self.call("network", "create", "--internal", "--label", self.label, self.name)
        if not re.fullmatch("[0-9a-f]{64}", self.network):
            raise RuntimeError("Unexpected network ID")
        print("Internal network", self.name, flush=True)
        passwords = {name: secrets.token_hex(24) for name in SERVICES}
        broker = {"RABBITMQ_USERNAME": "it", "RABBITMQ_PASSWORD": secrets.token_hex(24)}
        self.create("mysql", MYSQL, {"MYSQL_ROOT_PASSWORD": secrets.token_hex(24)})
        self.create("rabbit", RABBIT, {"RABBITMQ_DEFAULT_USER": "it",
                    "RABBITMQ_DEFAULT_PASS": broker["RABBITMQ_PASSWORD"]})
        self.create("probe", JRE, {**broker, **{s.upper() + "_PWD": v for s, v in passwords.items()}},
                    "-c", "while :; do sleep 60; done", entrypoint="sh", copy=(work, "/tmp/probe"))
        db = self.created["mysql"]
        for _ in range(90):
            if self.call("exec", db, "mysqladmin", "-h127.0.0.1", "ping", "--silent",
                         optional=True) is not None:
                break
            time.sleep(2)
        else:
            raise RuntimeError("MySQL did not start")
        for service, password in passwords.items():
            self.call("exec", "-i", db, "sh", "-c", 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot',
                      stdin=f"CREATE DATABASE it_{service}; CREATE USER '{service}'@'%' IDENTIFIED BY '{password}'; "
                            f"GRANT ALL ON it_{service}.* TO '{service}'@'%';")
        probe = self.created["probe"]
        print(self.call("exec", probe, *JAVA, "prepare"), flush=True)
        public = self.call("exec", probe, "cat", "/tmp/probe/public.txt")
        key = secrets.token_hex(32)
        for service in SERVICES:
            env = {**broker, "RABBITMQ_HOST": "rabbit", "DB_USERNAME": service,
                   "DB_PASSWORD": passwords[service], "JWT_PUBLIC_KEY_BASE64": public,
                   "MANAGEMENT_TRACING_ENABLED": "false", "NOTIFICATION_EMAIL_ENABLED": "false",
                   service.upper() + "_DB_URL": f"jdbc:mysql://mysql:3306/it_{service}"
                   "?serverTimezone=UTC&allowPublicKeyRetrieval=true&sslMode=DISABLED"}
            if service in ("profile", "review"):
                env["PROFILE_REVIEW_API_KEY"] = key
            if service == "profile":
                env["REVIEW_SERVICE_URL"] = "http://review:8088"
            self.create(service, JRE, env, "-Xmx384m", "-XX:ActiveProcessorCount=2", "-jar",
                        "/tmp/app.jar", entrypoint="java", copy=(apps[service], "/tmp/app.jar"))
        print("Waiting for Profile, Notification and Review...", flush=True)
        print(self.call("exec", probe, *JAVA, "test", timeout=420), flush=True)

    def cleanup(self):
        # Never select other containers, volumes, networks or Compose projects for removal.
        for cid in reversed(list(self.created.values())):
            self.call("rm", "-f", "-v", cid, optional=True)
        if self.network and re.fullmatch("[0-9a-f]{64}", self.network):
            self.call("network", "rm", self.network, optional=True)
        leftovers = self.call("ps", "-aq", "--filter", "label=" + self.label)
        networks = self.call("network", "ls", "-q", "--filter", "label=" + self.label)
        volumes = self.volumes.intersection(self.call("volume", "ls", "-q").split())
        if leftovers or networks or volumes:
            raise RuntimeError(f"Check test resources {self.name}: {leftovers} {networks} {volumes}")
        print("Cleanup verified: no test containers, network or anonymous volumes remain.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Compile and inspect artifacts only")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="rating-it-") as folder:
        work = Path(folder)
        apps = build_probe(work)
        if args.check:
            return
        lab = Lab()
        try:
            lab.execute(work, apps)
        except Exception:
            for name, cid in lab.created.items():
                if name in SERVICES:
                    log = lab.call("logs", "--tail", "150", cid, optional=True) or ""
                    for line in log.splitlines():
                        if "Caused by:" in line or "APPLICATION FAILED" in line:
                            print(name, line[:250], file=sys.stderr)
            raise
        finally:
            lab.cleanup()
    print("PASS Docker rating integration")


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError, subprocess.TimeoutExpired) as error:
        sys.exit(f"FAILED: {error}")
