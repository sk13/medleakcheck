#!/usr/bin/env bash
# Builds MedLeakCheck Record with Docker only (nothing is installed on the host):
#   1. builds the image `medleakcheck-android-build` (JDK 17 + Android SDK 35, see Dockerfile)
#   2. in a container with the project mounted: JVM unit tests, Android lint, assembleDebug
#      (the Gradle distribution + dependency cache live in the named docker volume `medleakcheck-gradle-cache`,
#       so repeated builds are fast)
#   3. copies the APK to dist/medleakcheck-record-debug.apk and gives all outputs back to the invoking user
#
#   ./build-apk.sh            tests + lint + APK (+ screenshots if SCREENSHOTS=1)
#   ./build-apk.sh fast       APK only (no tests, no lint)
#   SCREENSHOTS=1 ./build-apk.sh   additionally renders the main screens to docs/screenshots/*.png (Paparazzi)
set -euo pipefail
cd "$(dirname "$0")"

IMAGE="medleakcheck-android-build:jdk17-sdk35"
VOLUME="medleakcheck-gradle-cache"
MODE="${1:-full}"

# Inside the full repository keep the test resources in sync with the real API samples.
if [ -d ../docs/samples ]; then
  mkdir -p app/src/test/resources/samples
  for f in personas auth_token me_records_lena me_exposure_lena studies evaluate_diab_lena me_consents_lena me_alerts_lena incidents; do
    cp -f "../docs/samples/$f.json" "app/src/test/resources/samples/$f.json"
  done
fi

docker build -t "$IMAGE" .
mkdir -p dist docs/screenshots

if [ "$MODE" = "fast" ]; then TASKS="assembleDebug"; else TASKS="testDebugUnitTest lintDebug assembleDebug"; fi
if [ "${SCREENSHOTS:-0}" = "1" ]; then TASKS="$TASKS recordPaparazziDebug -Pscreenshots"; fi

docker run --rm \
  -e HOST_UID="$(id -u)" -e HOST_GID="$(id -g)" -e TASKS="$TASKS" -e SCREENSHOTS="${SCREENSHOTS:-0}" \
  -v "$PWD":/project -v "$VOLUME":/root/.gradle -w /project "$IMAGE" \
  bash -euo pipefail -c '
    # the container runs as root: always hand build outputs back to the host user, even if the build fails
    trap "chown -R $HOST_UID:$HOST_GID /project/app/build /project/build /project/.gradle /project/.kotlin /project/dist /project/docs /project/app/src/test/snapshots 2>/dev/null || true" EXIT

    ./gradlew --no-daemon --console=plain $TASKS

    cp app/build/outputs/apk/debug/app-debug.apk dist/medleakcheck-record-debug.apk

    if [ "$SCREENSHOTS" = "1" ] && [ -d app/src/test/snapshots/images ]; then
      rm -f docs/screenshots/*.png
      for f in app/src/test/snapshots/images/*.png; do
        # org.medleakcheck.record_ScreenshotTest_<test>_<name>.png -> <name>.png
        cp "$f" "docs/screenshots/$(basename "$f" | sed -E "s/^[^_]*_[^_]*_[^_]*_//")"
      done
      rm -rf app/src/test/snapshots
    fi

    echo "== APK check"
    ls -l dist/medleakcheck-record-debug.apk
    aapt2 dump badging dist/medleakcheck-record-debug.apk | grep -E "^package:|application-label:|minSdkVersion|targetSdkVersion"
    apkanalyzer apk summary dist/medleakcheck-record-debug.apk
    unzip -l dist/medleakcheck-record-debug.apk | grep -E "classes[0-9]*\.dex|AndroidManifest.xml|resources.arsc"
  '

echo
echo "APK: $PWD/dist/medleakcheck-record-debug.apk"
echo "Install:  adb install -r dist/medleakcheck-record-debug.apk"
