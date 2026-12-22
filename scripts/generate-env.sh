#!/usr/bin/env bash
# Creates ".env" from ".env.example" and replaces every CHANGE_ME with a random secret.
# Usage (from anywhere):  bash scripts/generate-env.sh
set -eu

cd "$(dirname "$0")/.."

if [ -f .env ]; then
  echo ".env already exists. Delete it first if you want a fresh one." >&2
  exit 1
fi

random_value() {
  LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c "$1"
}

# A letter and a digit are appended so the password always satisfies the user-service rules.
ADMIN_PASSWORD_VALUE="$(random_value 16)Aa1"

while IFS= read -r line || [ -n "$line" ]; do
  case "$line" in
    ADMIN_PASSWORD=CHANGE_ME) echo "ADMIN_PASSWORD=${ADMIN_PASSWORD_VALUE}" ;;
    JWT_SECRET=CHANGE_ME)     echo "JWT_SECRET=$(random_value 64)" ;;
    *=CHANGE_ME)              echo "${line%%=*}=$(random_value 24)" ;;
    *)                        printf '%s\n' "$line" ;;
  esac
done < .env.example > .env

ADMIN_EMAIL_VALUE="$(grep '^ADMIN_EMAIL=' .env | cut -d= -f2-)"
echo "Created .env with generated secrets."
echo "Admin login for the dashboard:  ${ADMIN_EMAIL_VALUE}  /  ${ADMIN_PASSWORD_VALUE}"
