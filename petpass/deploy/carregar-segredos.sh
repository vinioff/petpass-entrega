#!/bin/sh
set -eu
umask 077
dest=${1:-.env}
base=${SSM_PREFIX:-/petpass/prod}
tmp=$(mktemp "${dest}.XXXXXX")
trap 'rm -f "$tmp"' EXIT
# Preserva a configuração não sensível e substitui o destino atomicamente.
sed -E '/^(DB_(ADMIN_|MIGRATION_)?PASSWORD|GROQ_API_KEY)(_FILE)?=/d' "${dest:-.env}" > "$tmp" 2>/dev/null || sed -E '/^(DB_(ADMIN_|MIGRATION_)?PASSWORD|GROQ_API_KEY)(_FILE)?=/d' .env.example > "$tmp"
for key in DB_ADMIN_PASSWORD DB_MIGRATION_PASSWORD DB_PASSWORD GROQ_API_KEY; do
  value=$(aws ssm get-parameter --name "$base/$key" --with-decryption --query Parameter.Value --output text)
  case "$value" in ""|*[!a-zA-Z0-9._-]*) echo "Use valores gerados com alfabeto seguro para dotenv" >&2; exit 1;; esac
  printf '%s=%s\n' "$key" "$value" >> "$tmp"
done
mv "$tmp" "$dest"
