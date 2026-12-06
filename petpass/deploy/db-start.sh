#!/bin/sh
set -eu
[ -z "${DB_ADMIN_PASSWORD_FILE:-}" ] || POSTGRES_PASSWORD=$(cat "$DB_ADMIN_PASSWORD_FILE")
[ -z "${DB_MIGRATION_PASSWORD_FILE:-}" ] || DB_MIGRATION_PASSWORD=$(cat "$DB_MIGRATION_PASSWORD_FILE")
[ -z "${DB_PASSWORD_FILE:-}" ] || DB_PASSWORD=$(cat "$DB_PASSWORD_FILE")
export POSTGRES_PASSWORD DB_MIGRATION_PASSWORD DB_PASSWORD
for value in "$POSTGRES_PASSWORD" "$DB_MIGRATION_PASSWORD" "$DB_PASSWORD"; do
  [ "${#value}" -ge 12 ] || { echo "Defina senhas de banco com ao menos 12 caracteres" >&2; exit 1; }
  case "$value" in ""|postgres|password|changeme|exemplo*|troque*) echo "Configure senhas de banco próprias" >&2; exit 1;; esac
done
exec docker-entrypoint.sh postgres
