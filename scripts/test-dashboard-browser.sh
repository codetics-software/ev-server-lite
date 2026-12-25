#!/usr/bin/env bash
# EV Supervision Lite — built by Kevin Vavelin, Codetics
# https://codetics.fr
# Copyright (c) 2026 Kevin Vavelin, Codetics
# SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
export EV_LOCAL_TEST_DIR
EV_LOCAL_TEST_DIR=$(mktemp -d "${TMPDIR:-/tmp}/ev-browser.XXXXXXXX")
export EV_LOCAL_TEST_CLASSPATH="$EV_LOCAL_TEST_DIR/classpath.txt"
export NEXT_TELEMETRY_DISABLED=1
port=${EV_BROWSER_PORT:-33661}
export CAPTURE_ORIGIN="http://127.0.0.1:$port"
export APP_PUBLIC_URL="$CAPTURE_ORIGIN"
echo "Browser test directory: $EV_LOCAL_TEST_DIR"

(
  cd ev-server
  ./mvnw -B -ntp -Dkotlin.compiler.daemon=false test-compile dependency:build-classpath \
    "-Dmdep.outputFile=$EV_LOCAL_TEST_DIR/deps.txt"
)
printf '%s:%s:%s' "$root/ev-server/target/test-classes" "$root/ev-server/target/classes" \
  "$(cat "$EV_LOCAL_TEST_DIR/deps.txt")" > "$EV_LOCAL_TEST_CLASSPATH"

cd ev-dashboard
./node_modules/.bin/next dev --webpack -H 127.0.0.1 -p "$port" &
server=$!
stop_dashboard() {
  kill "$server" 2>/dev/null || true
  wait "$server" 2>/dev/null || true
}
trap stop_dashboard EXIT
for attempt in {1..60}; do
  kill -0 "$server" || exit 1
  if curl -fs --max-time 180 "$CAPTURE_ORIGIN/api/backend/api/v1/public/workspaces/options" -o /dev/null; then
    test -s "$EV_LOCAL_TEST_DIR/.local/browser-credentials.json"
    npm run test:browser
    exit 0
  elif [[ $? != 7 ]]; then
    echo "Local browser fixture setup failed" >&2
    exit 1
  fi
  sleep 1
done
echo "Local test server did not become ready" >&2
exit 1
