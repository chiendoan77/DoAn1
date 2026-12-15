#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
backend_root="$repo_root/back-end"
services=(
  "identity-service:doan1_identity"
  "profile-service:doan1_profile"
  "catalog-service:doan1_catalog"
  "booking-service:doan1_booking"
  "review-service:doan1_review"
  "notification-service:doan1_notification"
)
schemas=(
  doan1_identity
  doan1_profile
  doan1_catalog
  doan1_booking
  doan1_review
  doan1_notification
)
found_cross_schema_reference=0

for service in "${services[@]}"; do
  module="${service%%:*}"
  owner_schema="${service#*:}"

  for schema in "${schemas[@]}"; do
    [[ "$schema" == "$owner_schema" ]] && continue
    pattern="(^|[^[:alnum:]_])${schema}[.][[:alnum:]_]+"

    for source_dir in \
      "$backend_root/$module/src/main/java" \
      "$backend_root/$module/src/main/resources/db/migration"; do
      [[ -d "$source_dir" ]] || continue

      if grep -RInE "$pattern" "$source_dir"; then
        printf 'Cross-schema reference: %s must not access %s\n' "$module" "$schema" >&2
        found_cross_schema_reference=1
      else
        grep_status=$?
        if [[ "$grep_status" -gt 1 ]]; then
          exit "$grep_status"
        fi
      fi
    done
  done
done

if [[ "$found_cross_schema_reference" -ne 0 ]]; then
  exit 1
fi

printf 'No cross-schema references found in domain service source or migrations.\n'
