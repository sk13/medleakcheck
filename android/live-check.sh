#!/usr/bin/env bash
# Runs the app's own network layer (ApiClient + DTOs + request-building logic) against a REAL MedLeakCheck backend:
# demo-login -> exposure -> records -> alerts -> consents -> evaluate (minimum request, all items, hand-made
# selection, every suggestion applied) for every demo person and every study, plus the 401 / 422 / 404 cases.
#
#   ./live-check.sh                              read-only check against http://localhost:8000
#   ./live-check.sh http://localhost:8010        another backend URL (the container uses the host network)
#   ./live-check.sh http://localhost:8010 write  ALSO gives + withdraws a consent for the demo person "Jonas" and
#                                                marks all his alerts read. Mutates the backend: use a throw-away instance!
#
# A server behind HTTP Basic auth: export MEDLEAKCHECK_LIVE_USER and MEDLEAKCHECK_LIVE_PASSWORD before the call (the values are
# handed to the container through the environment, not on the command line), e.g.
#   read -rs MEDLEAKCHECK_LIVE_PASSWORD; export MEDLEAKCHECK_LIVE_PASSWORD MEDLEAKCHECK_LIVE_USER=staff
#   ./live-check.sh https://medleakcheck.trustworthy6g.net
set -euo pipefail
cd "$(dirname "$0")"

URL="${1:-http://localhost:8000}"
WRITE="${2:-}"
IMAGE="medleakcheck-android-build:jdk17-sdk35"
VOLUME="medleakcheck-gradle-cache"

docker build -q -t "$IMAGE" . > /dev/null

docker run --rm --network host \
  -e MEDLEAKCHECK_LIVE_URL="$URL" \
  -e MEDLEAKCHECK_LIVE_WRITE="$([ "$WRITE" = "write" ] && echo 1 || echo 0)" \
  -e MEDLEAKCHECK_LIVE_USER -e MEDLEAKCHECK_LIVE_PASSWORD \
  -e HOST_UID="$(id -u)" -e HOST_GID="$(id -g)" \
  -v "$PWD":/project -v "$VOLUME":/root/.gradle -w /project "$IMAGE" \
  bash -c '
    trap "chown -R $HOST_UID:$HOST_GID /project/app/build /project/build /project/.gradle /project/.kotlin 2>/dev/null || true" EXIT
    ./gradlew --no-daemon --console=plain cleanTestDebugUnitTest testDebugUnitTest --tests "*LiveBackendTest*" 2>&1 | grep -E "\[live\]|PASSED|FAILED|SKIPPED|BUILD|Assertion|Exception|expected" 
    exit ${PIPESTATUS[0]}
  '
