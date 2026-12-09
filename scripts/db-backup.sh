#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
docker_ready
wait_for_mysql

backup_dir="${MERIDIAN_BACKUP_DIR:-$MERIDIAN_ROOT/backups}"
mkdir -p "$backup_dir"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
archive="$backup_dir/meridian-$MYSQL_DATABASE-$timestamp.sql.gz"

log "Creating database backup: $archive"
compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" exec mysqldump --single-transaction --quick --lock-tables=false --routines --events --triggers -h127.0.0.1 -u"$MYSQL_USER" "$MYSQL_DATABASE"' \
  | gzip -c > "$archive"

sha256_file "$archive" > "$archive.sha256"
log "Database backup written: $archive"
log "Database backup checksum: $archive.sha256"
