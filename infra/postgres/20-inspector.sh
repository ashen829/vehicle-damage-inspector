#!/bin/sh
# Runs once, when the database volume is new. Two logins for our own database:
#   inspector_migrator  owns the tables, used only while updating them
#   inspector_app       used by the API, cannot change tables or their security rules
set -eu
psql -v ON_ERROR_STOP=1 -v migrator="$MIGRATOR_DB_PASSWORD" -v app="$APP_DB_PASSWORD" \
  -U postgres -d inspector <<'SQL'
CREATE ROLE inspector_migrator LOGIN PASSWORD :'migrator';
CREATE ROLE inspector_app LOGIN PASSWORD :'app';
GRANT CONNECT ON DATABASE inspector TO inspector_migrator, inspector_app;
CREATE SCHEMA inspector AUTHORIZATION inspector_migrator;
GRANT USAGE ON SCHEMA inspector TO inspector_app;
ALTER ROLE inspector_migrator SET search_path = inspector;
ALTER ROLE inspector_app SET search_path = inspector;
SQL
