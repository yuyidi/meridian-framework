#!/usr/bin/env bash

# Shared functions for Meridian release tooling. This file is sourced, not executed.
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
  echo "scripts/lib/release.sh must be sourced" >&2
  exit 1
fi

MERIDIAN_ROOT="${MERIDIAN_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}"
MERIDIAN_ENV_FILE="${MERIDIAN_ENV_FILE:-$MERIDIAN_ROOT/.env.production}"
MERIDIAN_PROD_COMPOSE_FILE="${MERIDIAN_PROD_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.prod.yml}"
MERIDIAN_MIGRATION_COMPOSE_FILE="${MERIDIAN_MIGRATION_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.migration.yml}"
MERIDIAN_RELEASE_COMPOSE_FILE="${MERIDIAN_RELEASE_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.release.yml}"
MERIDIAN_COMPOSE_PROJECT_NAME="${MERIDIAN_COMPOSE_PROJECT_NAME:-meridian-production}"
DOCKER="${DOCKER:-docker}"
GIT="${GIT:-git}"
CURL="${CURL:-curl}"
TAR="${TAR:-tar}"
CMP="${CMP:-cmp}"
FIND="${FIND:-find}"

log() {
  printf '[meridian-release] %s\n' "$1"
}

fail() {
  printf '[meridian-release] ERROR: %s\n' "$1" >&2
  exit 1
}

unexpected_error() {
  local status=$?
  printf '[meridian-release] ERROR: Unexpected command failure (exit %d) in %s at line %s\n' \
    "$status" "${BASH_SOURCE[1]:-unknown}" "${BASH_LINENO[0]:-unknown}" >&2
  exit "$status"
}

enable_unexpected_error_context() {
  set -E
  trap unexpected_error ERR
}

require_file() {
  local file="$1"
  if [[ ! -f "$file" ]]; then
    fail "Required file does not exist: $file"
  fi
}

require_env_file() {
  local file="$1"
  require_file "$file"
  load_env "$file"
}

load_env() {
  local file="$1"
  require_file "$file"
  set -a
  # shellcheck disable=SC1090
  source "$file"
  set +a
}

require_env() {
  local name
  for name in "$@"; do
    if [[ -z "${!name:-}" ]]; then
      fail "$name is required in $MERIDIAN_ENV_FILE"
    fi
  done
}

require_semver() {
  local version="$1"
  if [[ ! "$version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    fail "Release version must match vMAJOR.MINOR.PATCH: $version"
  fi
}

docker_ready() {
  if ! "$DOCKER" info >/dev/null 2>&1; then
    fail "Docker daemon is unavailable. Start Docker and retry."
  fi
}

compose_app() {
  "$DOCKER" compose \
    -p "$MERIDIAN_COMPOSE_PROJECT_NAME" \
    -f "$MERIDIAN_PROD_COMPOSE_FILE" \
    -f "$MERIDIAN_RELEASE_COMPOSE_FILE" \
    --env-file "$MERIDIAN_ENV_FILE" \
    "$@"
}

compose_database() {
  "$DOCKER" compose \
    -p "$MERIDIAN_COMPOSE_PROJECT_NAME" \
    -f "$MERIDIAN_PROD_COMPOSE_FILE" \
    -f "$MERIDIAN_MIGRATION_COMPOSE_FILE" \
    --env-file "$MERIDIAN_ENV_FILE" \
    "$@"
}

compose() {
  compose_app "$@"
}

wait_for_mysql() {
  compose_database up -d mysql

  local attempt
  for ((attempt = 1; attempt <= 60; attempt++)); do
    if compose_database exec -T mysql mysqladmin ping --silent; then
      log "MySQL is healthy"
      return 0
    fi
    if ((attempt == 60)); then
      fail "MySQL did not become healthy"
    fi
    sleep 2
  done
}

image_reference() {
  local registry="$1"
  local image_name="$2"
  local tag="$3"
  printf '%s/%s:%s\n' "$registry" "$image_name" "$tag"
}

resolve_image_digest() {
  local image="$1"
  RESOLVED_IMAGE_DIGEST="$("$DOCKER" image inspect --format '{{index .RepoDigests 0}}' "$image")"
  if [[ ! "$RESOLVED_IMAGE_DIGEST" =~ @sha256:[0-9a-f]{64}$ ]]; then
    fail "Image does not have a resolvable SHA-256 digest: $image"
  fi
}

verify_release_checkout() {
  local version="$1"

  if [[ "${MERIDIAN_SKIP_CLEAN_TAG_CHECK:-false}" == "true" ]]; then
    verify_migration_bundle
    return
  fi

  local tag_commit
  local head_commit
  local working_tree
  if ! tag_commit="$("$GIT" rev-parse --verify "refs/tags/${version}^{commit}")"; then
    fail "Release tag does not exist locally: $version"
  fi
  if ! working_tree="$("$GIT" status --porcelain)"; then
    fail "Unable to inspect the working tree"
  fi
  local status_line
  local has_unexpected_changes=false
  if [[ -z "$working_tree" ]]; then
    :
  else
    while IFS= read -r status_line; do
      if [[ "$status_line" != '?? .env.production' ]]; then
        has_unexpected_changes=true
        break
      fi
    done <<< "$working_tree"
  fi
  if [[ "$has_unexpected_changes" == true ]]; then
    fail "Working tree is not clean at the release tag"
  fi
  if ! head_commit="$("$GIT" rev-parse HEAD)"; then
    fail "Unable to resolve HEAD"
  fi
  if [[ "$head_commit" != "$tag_commit" ]]; then
    fail "HEAD does not match release tag $version"
  fi
  log "Verified clean checkout at release tag $version"
}

verify_migration_bundle() {
  require_env MERIDIAN_MIGRATION_BUNDLE MERIDIAN_MIGRATION_CHECKSUM
  require_file "$MERIDIAN_MIGRATION_BUNDLE"
  require_file "$MERIDIAN_MIGRATION_CHECKSUM"

  local expected_digest
  local actual_digest
  local migration_dir="$MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration"
  local bundle_entries
  local local_entries
  local entry
  expected_digest="$(awk '{print $1}' "$MERIDIAN_MIGRATION_CHECKSUM")"
  actual_digest="$(sha256_file "$MERIDIAN_MIGRATION_BUNDLE" | awk '{print $1}')"
  if [[ -z "$expected_digest" || "$expected_digest" != "$actual_digest" ]]; then
    fail "Migration bundle checksum does not match"
  fi

  if ! bundle_entries="$(
    "$TAR" -tzf "$MERIDIAN_MIGRATION_BUNDLE" |
      while IFS= read -r entry; do
        [[ "$entry" != */ ]] && printf '%s\n' "$entry"
      done |
      sort
  )"; then
    fail "Unable to list the migration bundle"
  fi
  if ! local_entries="$(
    cd "$migration_dir" &&
      "$FIND" . -type f | sort
  )"; then
    fail "Unable to inventory local migration files"
  fi
  if [[ "$bundle_entries" != "$local_entries" ]]; then
    fail "Migration bundle does not match the local migration directory"
  fi

  while IFS= read -r entry; do
    if ! "$TAR" -xOf "$MERIDIAN_MIGRATION_BUNDLE" "$entry" | "$CMP" -s - "$migration_dir/$entry"; then
      fail "Migration bundle contents do not match: $entry"
    fi
  done <<< "$bundle_entries"
  log "Verified published migration bundle checksum"
}

sha256_file() {
  local file="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file"
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$file"
  else
    fail "Neither sha256sum nor shasum is available"
  fi
}

wait_for_http() {
  local url="$1"
  local label="$2"
  local attempts="${MERIDIAN_HTTP_ATTEMPTS:-60}"
  local interval="${MERIDIAN_HTTP_INTERVAL_SECONDS:-2}"
  local attempt
  local status

  for ((attempt = 1; attempt <= attempts; attempt++)); do
    status="$("$CURL" \
      --silent \
      --show-error \
      --max-time 5 \
      --output /dev/null \
      --write-out '%{http_code}' \
      "$url" 2>/dev/null || true)"
    if [[ "$status" == "200" ]]; then
      log "$label is available: $url"
      return 0
    fi
    printf '[meridian-release] Waiting for %s (HTTP %s, %d/%d): %s\n' \
      "$label" "${status:-unavailable}" "$attempt" "$attempts" "$url" >&2
    sleep "$interval"
  done

  fail "$label did not become available: $url"
}
