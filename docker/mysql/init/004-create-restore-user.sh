#!/bin/bash
set -eu

if [ -z "${MYSQL_RESTORE_PASSWORD:-}" ]; then
    echo "MYSQL_RESTORE_PASSWORD is empty; skipping the schema restore account." >&2
    exit 0
fi

username=${MYSQL_RESTORE_USERNAME:-doan1_restore}
case "$username" in
    *[!A-Za-z0-9_]*|'')
        echo "Invalid MYSQL_RESTORE_USERNAME." >&2
        exit 1
        ;;
esac

escaped_password=$(printf '%s' "$MYSQL_RESTORE_PASSWORD" | sed -e 's/\\/\\\\/g' -e "s/'/''/g")
export MYSQL_PWD="${MYSQL_ROOT_PASSWORD}"

mysql_sql="CREATE USER IF NOT EXISTS '${username}'@'%' IDENTIFIED BY '${escaped_password}';"
mysql_sql="${mysql_sql} ALTER USER '${username}'@'%' IDENTIFIED BY '${escaped_password}';"
for database in doan1_identity doan1_profile doan1_catalog doan1_booking doan1_notification doan1_review; do
    mysql_sql="${mysql_sql} GRANT ALL PRIVILEGES ON \`${database}\`.* TO '${username}'@'%';"
done
mysql --protocol=socket --user=root --execute="$mysql_sql"
