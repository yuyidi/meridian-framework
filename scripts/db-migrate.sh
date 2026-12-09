#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
if [[ ! -d "$MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration" ]]; then
  fail "Required migration directory does not exist: $MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration"
fi
docker_ready
wait_for_mysql

if [[ "${MERIDIAN_SKIP_PREVALIDATE:-false}" != "true" ]]; then
  log "Validating database before migration"
  compose run --rm --no-deps flyway validate
else
  log "Skipping pre-migration validation by explicit request"
fi

log "Applying database migrations"
compose run --rm --no-deps flyway migrate

log "Validating database after migration"
compose run --rm --no-deps flyway validate
log "Database migrations applied and validated"
