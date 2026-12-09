#!/bin/bash
set -eu

state_dir=/var/lib/backup-worker
mkdir -p "$state_dir/work"
chown mysql:mysql "$state_dir" "$state_dir/work"
find "$state_dir/work" -type f -exec chown mysql:mysql {} +

for state_file in status.json status.tmp audit.jsonl backup-worker.lock; do
    if [ -e "$state_dir/$state_file" ]; then
        chown mysql:mysql "$state_dir/$state_file"
    fi
done

exec gosu mysql java -jar /app/app.jar
