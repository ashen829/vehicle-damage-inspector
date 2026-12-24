#!/usr/bin/env bash
# Local development stack.
#   scripts/dev.sh up        build and start everything, and wait until it is healthy
#   scripts/dev.sh services  start all but our own apps, to run those from the source
#   scripts/dev.sh test      check that the running stack behaves as we rely on
#   scripts/dev.sh down      stop, keep the data
#   scripts/dev.sh reset     stop and delete all local data
#   scripts/dev.sh ...       anything else goes to docker compose
set -euo pipefail
cd "$(dirname "$0")/../infra"

# Adds a random password for each name that .env does not have yet.
create_secrets() {
  (umask 077 && touch .env)
  local name
  for name in POSTGRES_PASSWORD RABBITMQ_PASSWORD STORAGE_SECRET_KEY \
    KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN_PASSWORD DEV_USER_PASSWORD DEV_CLIENT_SECRET \
    GRAFANA_PASSWORD MIGRATOR_DB_PASSWORD APP_DB_PASSWORD; do
    grep -q "^$name=" .env || echo "$name=$(openssl rand -hex 24)" >>.env
  done
}

start() {
  docker compose up --detach --build --wait --wait-timeout 300
  docker compose ps --format 'table {{.Service}}\t{{.Status}}\t{{.Ports}}'
}

# Every Compose command reads all passwords, including "down".
[[ -z "${1:-}" ]] || create_secrets
export COMPOSE_PROFILES=apps

case "${1:-}" in
  up) start ;;
  services)
    docker compose stop api capture console
    COMPOSE_PROFILES='' start
    ;;
  test)
    # Without the apps, only the services are checked.
    [[ -n "$(docker compose ps --quiet api)" ]] || export COMPOSE_PROFILES=
    python3 -m smoke
    ;;
  down) docker compose down ;;
  reset)
    read -r -p 'Delete all local development data? Type yes: ' answer
    [[ "$answer" == yes ]] || exit 1
    docker compose down --volumes
    rm -f .env
    ;;
  '') sed -n '2,8s/^# *//p' "../scripts/dev.sh" ;;
  *) docker compose "$@" ;;
esac
