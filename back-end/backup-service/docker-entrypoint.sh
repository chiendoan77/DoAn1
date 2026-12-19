#!/bin/bash
set -eu

state_dir=/var/lib/backup-worker

if [ "$(id -u)" -eq 0 ]; then
    mkdir -p "$state_dir/work"
    chown -R mysql:mysql "$state_dir"
    chmod 775 "$state_dir" "$state_dir/work"
fi

exec gosu mysql java -jar /app/app.jar
