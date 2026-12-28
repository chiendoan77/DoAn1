#!/bin/bash
set -eu
umask 077

state_dir=/var/lib/backup-worker

if [ "${1:-}" != recovery ] && [ -z "${BACKUP_RECOVERY_ONLY:-}" ] && [ "$(id -u)" -eq 0 ]; then
    mkdir -p "$state_dir/work"
    test ! -L "$state_dir/work"
    chown mysql:mysql "$state_dir" "$state_dir/work"
    chmod 700 "$state_dir" "$state_dir/work"
fi

exec gosu mysql java -jar /app/app.jar "$@"
