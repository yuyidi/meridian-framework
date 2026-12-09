#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"
enable_unexpected_error_context

bootstrap=false
case "${1:-}" in
  --bootstrap)
    bootstrap=true
    shift
    ;;
  '') ;;
  *)
    fail "Unknown db-migrate option: $1"
    ;;
esac
if (( $# > 0 )); then
  fail "db-migrate accepts at most --bootstrap"
fi

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
if [[ ! -d "$MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration" ]]; then
  fail "Required migration directory does not exist: $MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration"
fi
docker_ready
wait_for_mysql

if [[ "$bootstrap" == true ]]; then
  log "Bootstrap mode: skipping pre-migration validation"
elif [[ "${MERIDIAN_SKIP_PREVALIDATE:-false}" == "true" ]]; then
  log "Skipping pre-migration validation by explicit request"
else
  log "Validating database before migration"
  compose_database run --rm --no-deps flyway validate
fi

log "Applying database migrations"
compose_database run --rm --no-deps flyway migrate

log "Validating database after migration"
compose_database run --rm --no-deps flyway validate
log "Database migrations applied and validated"
