#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"
enable_unexpected_error_context

version=""
bootstrap=false
while (($# > 0)); do
  case "$1" in
    --bootstrap)
      bootstrap=true
      shift
      ;;
    --*)
      fail "Unknown release-deploy option: $1"
      ;;
    *)
      if [[ -n "$version" ]]; then
        fail "release-deploy accepts one release version"
      fi
      version="$1"
      shift
      ;;
  esac
done
if [[ -z "$version" ]]; then
  fail "A release version is required, for example: ./scripts/release-deploy.sh v0.1.0"
fi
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
verify_release_checkout "$version"

docker_ready
log "Verifying release image availability: $backend_image"
"$DOCKER" pull "$backend_image"
resolve_image_digest "$backend_image"
backend_digest="$RESOLVED_IMAGE_DIGEST"
log "Verifying release image availability: $frontend_image"
"$DOCKER" pull "$frontend_image"
resolve_image_digest "$frontend_image"
frontend_digest="$RESOLVED_IMAGE_DIGEST"
export MERIDIAN_BACKEND_IMAGE="$backend_digest"
export MERIDIAN_FRONTEND_IMAGE="$frontend_digest"

compose_app config --quiet
log "Release Compose configuration is valid with immutable image digests"
wait_for_mysql

if [[ "${MERIDIAN_SKIP_BACKUP:-false}" != "true" ]]; then
  "$SCRIPT_DIR/db-backup.sh"
else
  log "Skipping database backup by explicit request"
fi

if [[ "$bootstrap" == true ]]; then
  "$SCRIPT_DIR/db-migrate.sh" --bootstrap
else
  "$SCRIPT_DIR/db-validate.sh"
  "$SCRIPT_DIR/db-migrate.sh"
fi

log "Starting release images"
compose_app up -d backend frontend

wait_for_http "$MERIDIAN_BACKEND_HEALTH_URL" "Backend health endpoint"

if [[ "${MERIDIAN_SKIP_FRONTEND_CHECK:-false}" != "true" ]]; then
  wait_for_http "$MERIDIAN_FRONTEND_URL" "Frontend endpoint"
else
  log "Skipping frontend verification by explicit request"
fi

log "Backend image: $backend_digest"
log "Frontend image: $frontend_digest"
log "Deployed Meridian $version"
