#!/bin/bash
set -eu
umask 077

state_dir=/var/lib/backup-worker

if [ "${1:-}" != recovery ] && [ -z "${BACKUP_RECOVERY_ONLY:-}" ] && [ "$(id -u)" -eq 0 ]; then
    test ! -L "$state_dir"
    test ! -L "$state_dir/work"
    mkdir -p "$state_dir/work"
    # Migrate only files owned by the worker. Leave investigation holds and work contents intact.
    for name in status.json status.tmp audit.jsonl drill-history.jsonl backup-worker.lock; do
        path="$state_dir/$name"
        [[ ! -e "$path" && ! -L "$path" ]] && continue
        if [[ -L "$path" || ! -f "$path" || "$(stat -c %h "$path")" != 1 ]]; then
            echo "Unsafe backup state file: $name" >&2
            exit 1
        fi
        chown -h mysql:mysql "$path"
        chmod 600 "$path"
    done
    chown mysql:mysql "$state_dir" "$state_dir/work"
    chmod 700 "$state_dir" "$state_dir/work"
fi

exec gosu mysql java -jar /app/app.jar "$@"
