"""Disposable DR-08..13. Only synthetic data. Never accepts a target or reads .env."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from hashlib import sha256
from http.server import BaseHTTPRequestHandler, HTTPServer
import http.client
import json
import os
from pathlib import Path
import re
import subprocess
import time
import uuid

MYSQL = "mysql:8.0.46"
RABBIT = "rabbitmq:3.13.7-management-alpine"
ROLES = "identity profile catalog booking notification review".split()
ROOT = Path(__file__).resolve().parents[1]
RUN = "doan1-dr2-" + uuid.uuid4().hex[:12]
OUT = ROOT / "target" / "recovery-drills" / RUN
report = {"run": RUN, "mysql": MYSQL, "rabbitmq": RABBIT, "passed": [], "snapshots": {}}
containers = []
network = None


def check(ok, message):
    if not ok:
        raise RuntimeError(message)


def passed(case, **details):
    report["passed"].append(dict(case=case, **details))
    print(case, "PASS", flush=True)


def docker(*args, data=None, env=None, expect_error=None, timeout=90):
    result = subprocess.run(["docker", *args], input=data, capture_output=True,
                            env={**os.environ, **(env or {})}, timeout=timeout)
    if expect_error:
        check(result.returncode and expect_error in result.stderr, "expected denial missing")
    elif result.returncode:
        code = re.search(rb"ERROR [0-9]+", result.stderr)
        raise RuntimeError(f"Docker {args[0]} failed " + (code[0].decode() if code else ""))
    return result.stdout


def start(name, image, path, env, options=(), command=()):
    keys = [arg for key in env for arg in ("-e", key)]
    cid = docker("run", "-d", "--rm", "--pull=never", "--network", RUN,
                 "--name", RUN + "-" + name, "--tmpfs", path, *options,
                 *keys, image, *command, env=env).decode().strip()
    check(re.fullmatch("[0-9a-f]{64}", cid), "missing container ID")
    containers.append(cid)
    return cid


def stop(cid):
    check(cid in containers, "unknown container")
    docker("stop", "-t", "12", cid)
    containers.remove(cid)


def eventually(probe, seconds=90):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        if probe():
            return
        time.sleep(.25)
    raise RuntimeError("timeout waiting for " + probe.__name__)


class Database:
    def __init__(self, name):
        self.password = {"root": uuid.uuid4().hex}
        env = {"MYSQL_ROOT_PASSWORD": self.password["root"], "MYSQL_ROOT_HOST": "localhost"}
        for role in ROLES:
            self.password[role] = uuid.uuid4().hex
            env[role.upper() + "_DB_USERNAME"] = "doan1_" + role
            env[role.upper() + "_DB_PASSWORD"] = self.password[role]
        mounts = []
        for script in ("001-create-schemas.sql", "003-create-service-users.sh"):
            source = ROOT / "docker/mysql/init" / script
            mounts.extend(["--mount", f"type=bind,src={source},dst=/docker-entrypoint-initdb.d/{script},readonly"])
        self.cid = start(name, MYSQL, "/var/lib/mysql", env, mounts,
                         ["--server-id=1", "--log-bin=doan1-bin", "--binlog-format=ROW",
                          "--event-scheduler=OFF"])

        def ready():
            try:
                return (docker("exec", self.cid, "cat", "/proc/1/comm").strip() == b"mysqld"
                        and self.sql("SELECT 1") == "1")
            except RuntimeError:
                return False
        eventually(ready)
        self.uid = self.sql("SELECT @@server_uuid")

    def client(self, *args, role="root", **kwargs):
        user = "root" if role == "root" else "doan1_" + role
        return docker("exec", "-i", "-e", "MYSQL_PWD", self.cid, *args, "--user=" + user,
                      "--default-character-set=utf8mb4", env={"MYSQL_PWD": self.password[role]}, **kwargs)

    def sql(self, statement, role="root", error=None):
        data = statement.encode() if isinstance(statement, str) else statement
        return self.client("mysql", "--batch", "--skip-column-names", "--binary-mode",
                           role=role, data=data, expect_error=error).decode().strip()

    def position(self):
        return self.sql("SHOW MASTER STATUS").split()[:2]

    def fenced(self):
        return self.sql("SELECT @@global.super_read_only, @@global.read_only") == "1\t1"

    def freeze(self):
        self.sql("SET GLOBAL super_read_only=ON")
        check(self.fenced(), "fence failed")

    def snapshot(self, name):
        check(self.fenced(), "unfenced snapshot")
        log, pos = self.position()
        check(re.fullmatch(r"doan1-bin\.\d+", log) and pos.isdigit(), "bad coordinates")
        folder = OUT / self.uid / name
        folder.mkdir(parents=True)
        evidence = {}
        for line in self.sql("SHOW BINARY LOGS").splitlines():
            filename, size = line.split()[:2]
            check(re.fullmatch(r"doan1-bin\.\d+", filename) and size.isdigit(), "unexpected log")
            raw = docker("exec", self.cid, "cat", "/var/lib/mysql/" + filename)
            check(raw.startswith(b"\xfebin") and len(raw) == int(size), "bad log")
            evidence[filename] = save(folder / filename, raw)
        check(evidence[log]["bytes"] == int(pos), "log not at snapshot boundary")
        sql = self.client("mysqldump", "--single-transaction", "--source-data=2",
                          "--set-gtid-purged=OFF", "--no-tablespaces", "--hex-blob",
                          "--events", "--routines", "--triggers", "--skip-add-drop-table",
                          "--databases", *["doan1_" + r for r in ROLES])
        text = sql.decode("utf-8")
        coordinates = re.findall(
            r"^-- CHANGE (?:REPLICATION SOURCE|MASTER) TO (SOURCE|MASTER)_LOG_FILE='([^']+)',\s*\1_LOG_POS=(\d+);",
            text, re.MULTILINE)
        check(len(coordinates) == 1 and coordinates[0][1:] == (log, pos),
              f"dump coordinates {coordinates} differ from {log} {pos}")
        check(self.position() == [log, pos], "position changed during snapshot")
        check("Dump completed" in text, "incomplete dump")
        full = save(folder / "full.sql", sql)
        report["snapshots"][name] = dict(uuid=self.uid, log=log, position=int(pos),
                                         evidence=evidence, full=full)
        return folder / "full.sql", full["sha256"]

    def restore(self, snapshot):
        path, digest = snapshot
        data = path.read_bytes()
        check(sha256(data).hexdigest() == digest, "dump digest mismatch")
        check(self.sql("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema LIKE 'doan1%'")
              == "0", "target not empty")
        self.sql(data)
        self.freeze()


def save(path, raw):
    with path.open("xb") as f:
        f.write(raw)
    digest = sha256(raw).hexdigest()
    check(raw and sha256(path.read_bytes()).hexdigest() == digest, "archive mismatch")
    return {"bytes": len(raw), "sha256": digest}


def seed(db):
    for role in ROLES:
        db.sql(f"""USE doan1_{role};
            CREATE TABLE flyway_schema_history(version VARCHAR(10), checksum INT, success BOOLEAN);
            INSERT INTO flyway_schema_history VALUES('1',123,1);""", role)
    db.sql("""
        CREATE TABLE doan1_identity.accounts(id INT PRIMARY KEY, active BOOLEAN);
        INSERT INTO doan1_identity.accounts VALUES(1,1);
        CREATE TABLE doan1_profile.providers(id INT PRIMARY KEY, account_id INT, asset CHAR(64));
        CREATE TABLE doan1_catalog.packages(id INT PRIMARY KEY, provider_id INT);
        INSERT INTO doan1_catalog.packages VALUES(1,1);
        CREATE TABLE doan1_booking.bookings(id INT PRIMARY KEY, package_id INT, label VARCHAR(50));
        CREATE TABLE doan1_booking.outbox(event_id INT PRIMARY KEY, sent BOOLEAN);
        CREATE TABLE doan1_notification.notifications(event_id INT PRIMARY KEY);
        CREATE TABLE doan1_review.reviews(id INT PRIMARY KEY, booking_id INT);
    """)
    asset = b"profile-test-object"
    save(OUT / "asset", asset)
    db.sql(f"INSERT INTO doan1_profile.providers VALUES(1,1,'{sha256(asset).hexdigest()}')")


def booking(db, key, delay=0):
    db.sql(f"""USE doan1_booking; START TRANSACTION;
        INSERT INTO bookings VALUES({key},1,'Đặt lịch');
        INSERT INTO outbox VALUES({key},0);
        DO SLEEP({delay}); COMMIT;""", "booking")


def http_attempt(db, allowed, key):
    token = uuid.uuid4().hex

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            if self.path != "/" + token or not allowed:
                self.send_response(503)
            else:
                booking(db, key)
                self.send_response(201)
            self.end_headers()

        def log_message(self, *args):
            pass

    with HTTPServer(("127.0.0.1", 0), Handler) as server, ThreadPoolExecutor(1) as pool:
        server.timeout = 5
        request = pool.submit(server.handle_request)
        conn = http.client.HTTPConnection(*server.server_address, timeout=10)
        try:
            conn.request("POST", "/" + token)
            check(conn.getresponse().status == (201 if allowed else 503), "HTTP gate failed")
            request.result()
        finally:
            conn.close()

class Broker:
    def __init__(self):
        self.password = uuid.uuid4().hex
        start("mq", RABBIT, "/var/lib/rabbitmq",
              {"RABBITMQ_DEFAULT_USER": "drill", "RABBITMQ_DEFAULT_PASS": self.password})
        self.emails = []

    def api(self, db, url, body, method="POST"):
        config = f'user = "drill:{self.password}"\n'
        raw = docker("exec", "-i", db.cid, "curl", "--config", "-", "--noproxy", "*",
                     "-fsS", "--max-time", "5", "-X", method, "-H", "Content-Type: application/json",
                     "-d", json.dumps(body), f"http://{RUN}-mq:15672/api/{url}", data=config.encode())
        return json.loads(raw) if raw else None

    def setup(self, db):
        def declare():
            try:
                self.api(db, "queues/%2F/drill", {"durable": True, "auto_delete": False,
                                                  "arguments": {}}, "PUT")
                return True
            except RuntimeError:
                return False
        eventually(declare)

    def publish(self, db, key, duplicate=False):
        if not duplicate:
            check(db.sql(f"SELECT sent FROM doan1_booking.outbox WHERE event_id={key}", "booking")
                  == "0", "missing pending outbox")
        result = self.api(db, "exchanges/%2F/amq.default/publish",
                          {"properties": {"delivery_mode": 2}, "routing_key": "drill",
                           "payload": str(key), "payload_encoding": "string"})
        check(result["routed"], "unrouted")
        if not duplicate:
            db.sql(f"UPDATE doan1_booking.outbox SET sent=1 WHERE event_id={key}", "booking")

    def get(self, db, remove=False):
        rows = self.api(db, "queues/%2F/drill/get", {"count": 1, "encoding": "auto",
                        "ackmode": "ack_requeue_false" if remove else "ack_requeue_true"})
        return int(rows[0]["payload"]) if rows else None

    def consume(self, db, key):
        check(self.get(db) == key, "unexpected delivery")
        changed = db.sql(f"""INSERT INTO doan1_notification.notifications VALUES({key})
                             ON DUPLICATE KEY UPDATE event_id=event_id; SELECT ROW_COUNT()""", "notification")
        if changed == "1":
            self.emails.append(key)
        check(self.get(db, True) == key, "unexpected ack")


def verify(db, count, sent, delivered, review=True):
    check(db.fenced(), "verify requires fence")
    tables = dict(zip(ROLES, ["accounts", "providers", "packages", "bookings", "notifications", "reviews"]))
    expected = ["doan1_booking.outbox"]
    for role, table in tables.items():
        schema = "doan1_" + role
        expected.extend([schema + ".flyway_schema_history", schema + "." + table])
        grants = db.sql("SHOW GRANTS", role).splitlines()
        check(len(grants) == 2 and grants[0].startswith("GRANT USAGE ON *.*")
              and f"GRANT ALL PRIVILEGES ON `{schema}`.* TO" in grants[1], "unexpected grants")
        check(db.sql(f"SELECT * FROM {schema}.flyway_schema_history", role) == "1\t123\t1", "history")
    actual = db.sql("""SELECT CONCAT(table_schema,'.',table_name) FROM information_schema.tables
                       WHERE table_schema LIKE 'doan1%'""")
    check(sorted(actual.splitlines()) == sorted(expected), "unexpected tables")
    db.sql("SELECT * FROM doan1_identity.accounts", "booking", b"ERROR 1142")
    asset = sha256((OUT / "asset").read_bytes()).hexdigest()
    result = db.sql("""SELECT * FROM doan1_identity.accounts;
                       SELECT * FROM doan1_profile.providers;
                       SELECT * FROM doan1_catalog.packages;
                       SELECT * FROM doan1_booking.bookings ORDER BY id;
                       SELECT * FROM doan1_booking.outbox ORDER BY event_id;
                       SELECT * FROM doan1_notification.notifications ORDER BY event_id;
                       SELECT * FROM doan1_review.reviews;""")
    keys = range(1, count + 1)
    rows = ["1\t1", "1\t1\t" + asset, "1\t1"]
    rows += [f"{k}\t1\tĐặt lịch" for k in keys]
    rows += [f"{k}\t{int(k <= sent)}" for k in keys]
    rows += [str(k) for k in range(1, delivered + 1)]
    if review:
        rows.append("1\t1")
    check(result.splitlines() == rows, "business data mismatch")


def can_switch(target, expected_uuid, others, approved):
    return (approved and target.fenced() and target.sql("SELECT @@server_uuid") == expected_uuid
            and all(db.fenced() for db in others))


def rollback_route(old, candidate, before, baseline):
    # Any unaccounted change on either side requires reconciliation.
    if (old.fenced() and candidate.fenced() and old.position() == before
            and candidate.position() == baseline):
        return old
    return None


def promote(target, expected_uuid, others, approved):
    check(can_switch(target, expected_uuid, others, approved), "promotion blocked")
    check(target.sql("SELECT active FROM doan1_identity.accounts WHERE id=1", "identity") == "1",
          "read probe")
    target.sql("SET GLOBAL read_only=OFF")
    check(target.sql("SELECT @@read_only,@@super_read_only") == "0\t0"
          and all(db.fenced() for db in others), "dual writer")


def test_new_chain(db, previous):
    db.snapshot("new-chain")
    full = report["snapshots"]["new-chain"]
    log = full["log"]
    promote(db, db.uid, [previous], approved=True)
    # A controlled ROW transaction leaves the user-visible fixture unchanged.
    db.sql("""START TRANSACTION;
        UPDATE doan1_booking.bookings SET label='probe' WHERE id=4;
        UPDATE doan1_booking.bookings SET label='Đặt lịch' WHERE id=4;
        COMMIT;""", "booking")
    db.freeze()
    filename, pos = db.position()
    check(filename == log and int(pos) > full["position"], "missing new transaction")
    db.sql("FLUSH BINARY LOGS")
    next_log, _ = db.position()
    check(int(next_log.split(".")[-1]) == int(log.split(".")[-1]) + 1, "rotation gap")
    closed = docker("exec", db.cid, "cat", "/var/lib/mysql/" + log)
    prefix = (OUT / db.uid / "new-chain" / log).read_bytes()
    # MySQL clears LOG_EVENT_BINLOG_IN_USE_F in the FDE on normal close.
    check(len(closed) >= int(pos) and closed[:21] == prefix[:21]
          and closed[22:len(prefix)] == prefix[22:] and closed[21] == (prefix[21] & ~1),
          "rotated log does not continue snapshot")
    archive = OUT / db.uid / "binlogs"
    archive.mkdir()
    report["rotation"] = dict(closed=log, next=next_log, transactionEnd=int(pos),
                              archive=save(archive / log, closed))
    verify(db, 4, 4, 4)


def drill():
    mq = Broker()
    old = Database("source")
    seed(old)
    mq.setup(old)
    http_attempt(old, True, 1)
    mq.publish(old, 1)
    mq.consume(old, 1)
    old.sql("INSERT INTO doan1_review.reviews VALUES(1,1)", "review")
    reference = old.sql("SELECT * FROM doan1_review.reviews", "review")
    old.sql("DELETE FROM doan1_review.reviews WHERE id=1", "review")
    http_attempt(old, True, 2)
    mq.publish(old, 2)
    trx = "SELECT COUNT(*) FROM information_schema.innodb_trx WHERE trx_rows_modified>0"
    with ThreadPoolExecutor(1) as pool:
        job = pool.submit(booking, old, 3, 4)
        eventually(lambda: int(old.sql(trx)) > 0, 6)
        http_attempt(old, False, 4)
        job.result()
    old.freeze()
    mark = old.position()
    for role, sql in [("booking", "INSERT INTO doan1_booking.bookings VALUES(4,1,'job')"),
                      ("booking", "UPDATE doan1_booking.outbox SET sent=1 WHERE event_id=3"),
                      ("notification", "INSERT INTO doan1_notification.notifications VALUES(2)"),
                      ("root", "UPDATE doan1_identity.accounts SET active=0")]:
        old.sql(sql, role, b"ERROR 1290")
    for _ in range(3):
        time.sleep(.5)
        check(old.position() == mark and old.sql(trx) == "0" and mq.get(old) == 2, "unstable freeze")
    passed("DR-08", samples=3, rejectedWrites=4, http=503, drained=True)

    rollback = old.snapshot("rollback")
    candidate = Database("candidate")
    check(old.uid != candidate.uid, "same source")
    candidate.restore(rollback)
    verify(candidate, 3, 2, 1, False)
    passed("DR-09", restored=True, schemas=6)
    check(reference == "1\t1", "unexpected repair scope")
    candidate.sql("SET GLOBAL read_only=OFF")
    candidate.sql("INSERT INTO doan1_review.reviews VALUES(1,1)", "review")
    candidate.freeze()
    verify(candidate, 3, 2, 1)
    canonical = candidate.snapshot("verified")
    passed("DR-10", repairedReviews=1, retainedBookings=3)

    baseline = candidate.position()
    route = candidate
    check(not can_switch(route, old.uid, [old], True)
          and not can_switch(route, candidate.uid, [old], False), "unsafe route accepted")
    route = rollback_route(old, candidate, mark, baseline)
    check(route is old, "pre-write rollback unavailable")
    verify(route, 3, 2, 1, False)
    check(route.position() == mark, "source changed")
    passed("DR-11", rejectedWrongUUID=True, rejectedNoApproval=True, rollback="read-only")

    route = candidate
    promote(route, candidate.uid, [old], approved=True)
    check(not can_switch(old, old.uid, [candidate], True), "second writer permitted")
    http_attempt(route, True, 4)
    mq.consume(route, 2)
    mq.publish(route, 1, duplicate=True)
    mq.consume(route, 1)
    for key in (3, 4):
        mq.publish(route, key)
        mq.consume(route, key)
    route.freeze()
    verify(route, 4, 4, 4)
    check(mq.emails == [1, 2, 3, 4] and mq.get(route) is None, "side effect mismatch")
    passed("DR-12", bookings=4, deliveries=5, simulatedEmails=4, queueEmpty=True)

    post = route.snapshot("after-write")
    delta = route.sql("""SELECT * FROM doan1_booking.bookings WHERE id>3;
                         SELECT * FROM doan1_booking.outbox WHERE event_id>2 ORDER BY event_id;
                         SELECT * FROM doan1_notification.notifications WHERE event_id>1 ORDER BY event_id""")
    check(delta == "4\t1\tĐặt lịch\n3\t1\n4\t1\n2\n3\n4", "unapproved delta")
    report["delta"] = save(OUT / "delta.tsv", delta.encode())
    check(rollback_route(old, candidate, mark, baseline) is None, "blind rollback allowed")
    stop(old.cid)
    retry = Database("retry")
    retry.restore(canonical)
    verify(retry, 3, 2, 1)
    # Only the explicitly checked fixture delta may be applied. No side effects.
    retry.sql("SET GLOBAL read_only=OFF")
    retry.sql("""START TRANSACTION;
        INSERT INTO doan1_booking.bookings VALUES(4,1,'Đặt lịch');
        UPDATE doan1_booking.outbox SET sent=1 WHERE event_id=3;
        INSERT INTO doan1_booking.outbox VALUES(4,1);
        INSERT INTO doan1_notification.notifications VALUES(2),(3),(4); COMMIT;""")
    retry.freeze()
    verify(retry, 4, 4, 4)
    check(len({old.uid, candidate.uid, retry.uid}) == 3, "duplicate chain")
    test_new_chain(retry, candidate)
    for path, digest in (rollback, canonical, post):
        check(sha256(path.read_bytes()).hexdigest() == digest, "old dump changed")
    for name, snap in report["snapshots"].items():
        for filename, meta in snap["evidence"].items():
            path = OUT / snap["uuid"] / name / filename
            check(sha256(path.read_bytes()).hexdigest() == meta["sha256"], "old log changed")
    check(mq.get(retry) is None and mq.emails == [1, 2, 3, 4], "duplicate notification")
    passed("DR-13", blindRollbackBlocked=True, oldRemoved=True, rebuilt=True,
           retainedBookings=4, distinctSources=3, rotationVerified=True)


def main():
    global network
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", action="store_true", required=True)
    parser.parse_args()
    OUT.mkdir(parents=True)
    print(OUT, flush=True)
    report["started"] = datetime.now(timezone.utc).isoformat()
    try:
        network = docker("network", "create", "--internal", RUN).decode().strip()
        drill()
    finally:
        for cid in containers.copy():
            try:
                stop(cid)
            except (RuntimeError, subprocess.TimeoutExpired):
                print("Check cleanup:", cid)
        if network:
            try:
                docker("network", "rm", network)
                network = None
            except (RuntimeError, subprocess.TimeoutExpired):
                print("Check network:", RUN)
        report["cleaned"] = not containers and not network
        report["finished"] = datetime.now(timezone.utc).isoformat()
        (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
        check(report["cleaned"], "cleanup incomplete")


if __name__ == "__main__":
    main()
