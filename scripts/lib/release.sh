#!/usr/bin/env bash

# Shared functions for Meridian release tooling. This file is sourced, not executed.
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
  echo "scripts/lib/release.sh must be sourced" >&2
  exit 1
fi

MERIDIAN_ROOT="${MERIDIAN_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}"
MERIDIAN_ENV_FILE="${MERIDIAN_ENV_FILE:-$MERIDIAN_ROOT/.env.production}"
MERIDIAN_PROD_COMPOSE_FILE="${MERIDIAN_PROD_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.prod.yml}"
MERIDIAN_RELEASE_COMPOSE_FILE="${MERIDIAN_RELEASE_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.release.yml}"

log() {
  printf '[meridian-release] %s\n' "$1"
}

fail() {
  printf '[meridian-release] ERROR: %s\n' "$1" >&2
  exit 1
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
  if ! docker info >/dev/null 2>&1; then
    fail "Docker daemon is unavailable. Start Docker and retry."
  fi
}

compose() {
  docker compose \
    -f "$MERIDIAN_PROD_COMPOSE_FILE" \
    -f "$MERIDIAN_RELEASE_COMPOSE_FILE" \
    --env-file "$MERIDIAN_ENV_FILE" \
    "$@"
}

wait_for_mysql() {
  compose up -d mysql

  local attempt
  for ((attempt = 1; attempt <= 60; attempt++)); do
    if compose exec -T mysql mysqladmin ping --silent; then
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

  for ((attempt = 1; attempt <= attempts; attempt++)); do
    if curl --fail --silent --show-error --max-time 5 "$url" >/dev/null; then
      log "$label is available: $url"
      return 0
    fi
    printf '[meridian-release] Waiting for %s (%d/%d): %s\n' \
      "$label" "$attempt" "$attempts" "$url" >&2
    sleep "$interval"
  done

  fail "$label did not become available: $url"
}
