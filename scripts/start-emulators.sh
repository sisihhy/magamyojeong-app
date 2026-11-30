#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="/usr/sbin:$PATH"
command -v java >/dev/null || { echo "JDK 21 이상을 설치하고 JAVA_HOME을 설정해 주세요."; exit 1; }
args=(emulators:start --project demo-magamyojung --only auth,firestore,storage --export-on-exit .emulator-data)
if [[ -f .emulator-data/firebase-export-metadata.json ]]; then args+=(--import .emulator-data); fi
# demo- project, loopback ports, no service activation or billing changes.
exec npx --yes firebase-tools@14.14.0 "${args[@]}"
