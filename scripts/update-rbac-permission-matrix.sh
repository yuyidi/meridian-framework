#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT/backend"
./mvnw -pl meridian-server -am \
  -Dtest='RbacPermissionMatrixDocumentTests' \
  -DupdateRbacMatrix=true \
  -DfailIfNoTests=false \
  test
