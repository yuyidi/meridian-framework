#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"
enable_unexpected_error_context

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
docker_ready
wait_for_mysql

umask 077
backup_dir="${MERIDIAN_BACKUP_DIR:-$MERIDIAN_ROOT/backups}"
mkdir -p "$backup_dir"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
archive="$backup_dir/meridian-$MYSQL_DATABASE-$timestamp.sql.gz"
checksum="$archive.sha256"
if [[ -e "$archive" || -e "$checksum" ]]; then
  fail "Backup output already exists: $archive"
fi

archive_tmp="$(mktemp "$backup_dir/.meridian-$MYSQL_DATABASE-$timestamp.XXXXXX")"
checksum_tmp="$archive_tmp.sha256"
cleanup_backup() {
  rm -f "$archive_tmp" "$checksum_tmp" "$archive" "$checksum"
}
trap cleanup_backup EXIT

log "Creating database backup: $archive"
compose_database exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" exec mysqldump --single-transaction --quick --lock-tables=false --routines --events --triggers -h127.0.0.1 -u"$MYSQL_USER" "$MYSQL_DATABASE"' \
  | gzip -c > "$archive_tmp"

if [[ ! -s "$archive_tmp" ]]; then
  fail "Database backup archive is empty"
fi
gzip -t "$archive_tmp"
chmod 600 "$archive_tmp"
archive_digest="$(sha256_file "$archive_tmp" | awk '{print $1}')"
printf '%s  %s\n' "$archive_digest" "$(basename "$archive")" > "$checksum_tmp"
chmod 600 "$checksum_tmp"

mv "$archive_tmp" "$archive"
mv "$checksum_tmp" "$checksum"
trap - EXIT

log "Database backup written: $archive"
log "Database backup checksum: $checksum"
