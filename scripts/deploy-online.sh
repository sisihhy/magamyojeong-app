#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Deploy only this app's rules and indexes; do not change IAM, billing or existing data.
exec npx --yes firebase-tools@14.14.0 deploy \
  --project magamyojung-7f7a4 \
  --config firebase.online.json \
  --only firestore:rules,firestore:indexes,storage
