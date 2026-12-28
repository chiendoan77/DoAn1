#!/bin/bash
# Observe the unmodified CLI. Only fill the container's small private tmpfs in DR-06.
set -eu
test -z "${R2_ACCESS_KEY_ID:-}${R2_SECRET_ACCESS_KEY:-}${JWT_SECRET:-}${MYSQL_HOST:-}${MYSQL_PWD:-}${RECOVERY_MYSQL_ROOT_PASSWORD:-}"
test -n "${R2_RESTORE_ACCESS_KEY_ID:-}"
test "$R2_ENDPOINT" = https://fixture-r2:8443
test "$(stat -fc %T /dev/shm)" = tmpfs
getent hosts mysql-recovery >/dev/null
if getent hosts mysql >/dev/null; then exit 81; fi
read -r blocks bytes < <(stat -fc '%b %S' /dev/shm)
(( blocks * bytes <= 4194304 )) || exit 82
if [[ "${DR_LOW_SPACE:-0}" == 1 ]]; then
    dd if=/dev/zero of=/dev/shm/drill-fill bs="$bytes" count=$((blocks-1)) status=none
fi
echo 'DR_ISOLATED' >&2
bash /usr/local/bin/backup-service-entrypoint "$@" &
pid=$!
min=$blocks
while kill -0 "$pid" 2>/dev/null; do
    free=$(stat -fc %a /dev/shm)
    if (( free < min )); then min=$free; fi
    sleep 0.04
done
rc=0
wait "$pid" || rc=$?
echo "DR_TMP_BYTES=$(( (blocks-min)*bytes ))" >&2
exit "$rc"
