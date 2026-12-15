#!/bin/bash
set -eu

export MYSQL_PWD="${MYSQL_ROOT_PASSWORD}"

create_schema_user() {
    username=$1
    password=$2
    schema=$3

    case "$username" in
        *[!A-Za-z0-9_]*|'')
            echo "Invalid MySQL username for schema $schema." >&2
            exit 1
            ;;
    esac

    if [ -z "$password" ]; then
        echo "A non-empty database password is required for schema $schema." >&2
        exit 1
    fi

    escaped_password=$(printf '%s' "$password" | sed -e 's/\\/\\\\/g' -e "s/'/''/g")
    sql="CREATE USER IF NOT EXISTS '${username}'@'%' IDENTIFIED BY '${escaped_password}';"
    sql="${sql} ALTER USER '${username}'@'%' IDENTIFIED BY '${escaped_password}';"
    sql="${sql} GRANT ALL PRIVILEGES ON \`${schema}\`.* TO '${username}'@'%';"
    mysql --protocol=socket --user=root --execute="$sql"
}

create_schema_user "$IDENTITY_DB_USERNAME" "$IDENTITY_DB_PASSWORD" doan1_identity
create_schema_user "$PROFILE_DB_USERNAME" "$PROFILE_DB_PASSWORD" doan1_profile
create_schema_user "$CATALOG_DB_USERNAME" "$CATALOG_DB_PASSWORD" doan1_catalog
create_schema_user "$BOOKING_DB_USERNAME" "$BOOKING_DB_PASSWORD" doan1_booking
create_schema_user "$REVIEW_DB_USERNAME" "$REVIEW_DB_PASSWORD" doan1_review
create_schema_user "$NOTIFICATION_DB_USERNAME" "$NOTIFICATION_DB_PASSWORD" doan1_notification
