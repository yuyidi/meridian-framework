#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"
enable_unexpected_error_context

version="${1:-}"
require_semver "$version"
require_env_file "$MERIDIAN_ENV_FILE"
require_env \
  MERIDIAN_REGISTRY \
  MERIDIAN_BACKEND_IMAGE_NAME \
  MERIDIAN_FRONTEND_IMAGE_NAME \
  MERIDIAN_BACKEND_HEALTH_URL \
  MERIDIAN_FRONTEND_URL

if [[ "${MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE:-}" != "true" ]]; then
  fail "Set MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true after confirming the target database schema is compatible with $version"
fi

backend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_BACKEND_IMAGE_NAME" "$version")"
frontend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_FRONTEND_IMAGE_NAME" "$version")"
export MERIDIAN_BACKEND_IMAGE="$backend_image"
export MERIDIAN_FRONTEND_IMAGE="$frontend_image"

log "Rolling back application images to $version"
log "Database migrations are not changed by this command"
log "Schema compatibility acknowledged by operator"
docker_ready

log "Verifying rollback image availability: $backend_image"
"$DOCKER" pull "$backend_image"
resolve_image_digest "$backend_image"
backend_digest="$RESOLVED_IMAGE_DIGEST"
log "Verifying rollback image availability: $frontend_image"
"$DOCKER" pull "$frontend_image"
resolve_image_digest "$frontend_image"
frontend_digest="$RESOLVED_IMAGE_DIGEST"
export MERIDIAN_BACKEND_IMAGE="$backend_digest"
export MERIDIAN_FRONTEND_IMAGE="$frontend_digest"

compose_app config --quiet
log "Release Compose configuration is valid with immutable image digests"

log "Starting rollback images"
compose_app up -d backend frontend

wait_for_http "$MERIDIAN_BACKEND_HEALTH_URL" "Backend health endpoint"

if [[ "${MERIDIAN_SKIP_FRONTEND_CHECK:-false}" != "true" ]]; then
  wait_for_http "$MERIDIAN_FRONTEND_URL" "Frontend endpoint"
else
  log "Skipping frontend verification by explicit request"
fi

log "Rolled back application images to $version"
log "If a migration was applied, choose forward fix, compatible rollback, or explicit backup restore"
