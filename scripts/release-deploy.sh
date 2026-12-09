#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

version="${1:-}"
require_semver "$version"
require_env_file "$MERIDIAN_ENV_FILE"
require_env \
  MYSQL_DATABASE \
  MYSQL_USER \
  MYSQL_PASSWORD \
  MERIDIAN_REGISTRY \
  MERIDIAN_BACKEND_IMAGE_NAME \
  MERIDIAN_FRONTEND_IMAGE_NAME \
  MERIDIAN_BACKEND_HEALTH_URL \
  MERIDIAN_FRONTEND_URL

backend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_BACKEND_IMAGE_NAME" "$version")"
frontend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_FRONTEND_IMAGE_NAME" "$version")"
export MERIDIAN_BACKEND_IMAGE="$backend_image"
export MERIDIAN_FRONTEND_IMAGE="$frontend_image"

log "Preparing Meridian release $version"
docker_ready
compose config --quiet
log "Release Compose configuration is valid"
wait_for_mysql

if [[ "${MERIDIAN_SKIP_BACKUP:-false}" != "true" ]]; then
  "$SCRIPT_DIR/db-backup.sh"
else
  log "Skipping database backup by explicit request"
fi

"$SCRIPT_DIR/db-validate.sh"
"$SCRIPT_DIR/db-migrate.sh"

log "Pulling release images"
compose pull backend frontend
compose up -d backend frontend

wait_for_http "$MERIDIAN_BACKEND_HEALTH_URL" "Backend health endpoint"

if [[ "${MERIDIAN_SKIP_FRONTEND_CHECK:-false}" != "true" ]]; then
  wait_for_http "$MERIDIAN_FRONTEND_URL" "Frontend endpoint"
else
  log "Skipping frontend verification by explicit request"
fi

backend_digest="$(docker image inspect --format '{{index .RepoDigests 0}}' "$backend_image")"
frontend_digest="$(docker image inspect --format '{{index .RepoDigests 0}}' "$frontend_image")"

log "Backend image: $backend_digest"
log "Frontend image: $frontend_digest"
log "Deployed Meridian $version"
