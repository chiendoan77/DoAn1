#!/bin/bash
set -eu

if [ -z "${MYSQL_BACKUP_USERNAME:-}" ] || [ -z "${MYSQL_BACKUP_PASSWORD:-}" ]; then
    echo "MYSQL_BACKUP_USERNAME and MYSQL_BACKUP_PASSWORD must be configured." >&2
    exit 1
fi

escaped_username=$(printf '%s' "$MYSQL_BACKUP_USERNAME" | sed "s/'/''/g")
escaped_password=$(printf '%s' "$MYSQL_BACKUP_PASSWORD" | sed "s/'/''/g")
export MYSQL_PWD="${MYSQL_ROOT_PASSWORD}"

mysql_sql="CREATE USER IF NOT EXISTS '${escaped_username}'@'%' IDENTIFIED BY '${escaped_password}'; ALTER USER '${escaped_username}'@'%' IDENTIFIED BY '${escaped_password}'; GRANT LOCK TABLES, RELOAD, REPLICATION CLIENT, SHOW_ROUTINE ON *.* TO '${escaped_username}'@'%';"
for database in doan1_identity doan1_profile doan1_catalog doan1_booking doan1_notification doan1_review; do
    mysql_sql="${mysql_sql} GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON \`${database}\`.* TO '${escaped_username}'@'%';"
done
# The statement contains a password. Keep it off the mysql process command line.
mysql --protocol=socket --user=root <<< "$mysql_sql"
