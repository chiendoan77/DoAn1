#!/bin/bash
# Run inside the isolated backup image as documented in docs/BACKUP_HANDOVER.md.
set -eu
state=/var/lib/backup-worker
entry=/test-entrypoint.sh
if ! grep -q " $state tmpfs " /proc/mounts || [ ! -f "$entry" ] || [ -n "$(ls -A "$state")" ]; then
    echo "An empty, temporary worker volume and the test entrypoint are required" >&2
    exit 1
fi
umask 077
mkdir "$state/work"
cd "$state"
printf '%s\n' '{"legacy":true}' >status.json
echo original >audit.jsonl
echo previous >work/previous.txt
touch drill-history.jsonl backup-worker.lock status.tmp recovery-investigation.lock
mkdir -m 755 /tmp/test-bin
export PATH=/tmp/test-bin:$PATH
# Probe the same file operations as the Java worker after the privilege drop.
cat >/tmp/test-bin/java <<'PROBE'
#!/bin/bash
set -eu
test "$(id -un)" = mysql
if [ "${3:-}" = recovery ] || [ -n "${BACKUP_RECOVERY_ONLY:-}" ]; then exit 0; fi
cd /var/lib/backup-worker
grep -q '"legacy":true' status.json
cat status.json >status.tmp
mv status.tmp status.json
echo new >>audit.jsonl
echo drill >>drill-history.jsonl
echo locked >>backup-worker.lock
touch work/new
PROBE
chmod 755 /tmp/test-bin/java
bash "$entry" recovery
BACKUP_RECOVERY_ONLY=1 bash "$entry"
test "$(stat -c '%U:%a' status.json)" = root:600
bash "$entry"
bash "$entry"
test "$(cat audit.jsonl)" = $'original\nnew\nnew'
test "$(cat work/previous.txt)" = previous
test "$(stat -c '%U:%a' recovery-investigation.lock)" = root:600
for path in status.json audit.jsonl drill-history.jsonl backup-worker.lock; do
    test "$(stat -c '%U:%G:%a' "$path")" = mysql:mysql:600
done
echo "PASS legacy state, permissions, restart, recovery modes and investigation lock"
touch /tmp/outside
ln -s /tmp/outside status.tmp
if bash "$entry"; then exit 1; fi
test "$(stat -c '%U:%a' /tmp/outside)" = root:600
mv status.tmp saved-link
ln recovery-investigation.lock status.tmp
if bash "$entry"; then exit 1; fi
test "$(stat -c '%U:%a' recovery-investigation.lock)" = root:600
echo "PASS rejected symlink and hard link"
