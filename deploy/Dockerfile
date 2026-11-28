# One image that serves EVERYTHING: the Python API, both Angular apps and the Android app download (no nginx).
#   web app -> /          Console -> /console/          API -> /api, /docs          Android APK -> /downloads/medleakcheck-record.apk
# Build context is the repository root:   docker build -f deploy/Dockerfile .
# Not needed for the default `docker compose up` (that uses backend/Dockerfile + nginx containers).
#
# The Android stage downloads the Android SDK and Gradle dependencies (a few minutes on the first build; later builds reuse the BuildKit
# cache). Skip it with   --build-arg ANDROID_STAGE=android-none   (scripts/run-without-nginx.sh --no-android).
ARG ANDROID_STAGE=android-apk

# ---- 1) build the Angular apps ------------------------------------------------------------------
FROM node:22.23.2-slim AS frontend
WORKDIR /work
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
# the Console lives under /console/ on the same host as the web app
RUN npx ng build web --configuration production \
 && npx ng build dashboard --configuration production --base-href /console/

# ---- 2a) build the Android app (debug-signed APK) -------------------------------------------------
FROM eclipse-temurin:17-jdk-jammy AS android-apk
SHELL ["/bin/bash", "-euo", "pipefail", "-c"]
ENV ANDROID_HOME=/opt/android-sdk ANDROID_SDK_ROOT=/opt/android-sdk DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends curl unzip ca-certificates && rm -rf /var/lib/apt/lists/*
ARG CMDLINE_TOOLS_VERSION=11076708
RUN mkdir -p "$ANDROID_HOME/cmdline-tools" \
 && curl -fsSL -o /tmp/cmdline-tools.zip "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip" \
 && unzip -q /tmp/cmdline-tools.zip -d "$ANDROID_HOME/cmdline-tools" \
 && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" && rm /tmp/cmdline-tools.zip
ENV PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/build-tools/35.0.0:$PATH"
RUN (yes || true) | sdkmanager --licenses > /dev/null && sdkmanager "platforms;android-35" "build-tools;35.0.0"
WORKDIR /project
COPY android/ ./
RUN --mount=type=cache,target=/root/.gradle,id=medleakcheck-gradle \
    ./gradlew --no-daemon --console=plain assembleDebug \
 && mkdir -p /out && cp app/build/outputs/apk/debug/app-debug.apk /out/medleakcheck-record.apk
# version information for the web app's download page (always valid JSON, even if a field cannot be read)
RUN badging="$(aapt2 dump badging /out/medleakcheck-record.apk)" \
 && pkg="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$badging" | head -1)" \
 && vname="$(sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p" <<<"$badging" | head -1)" \
 && vcode="$(sed -n "s/^package:.* versionCode='\([0-9]*\)'.*/\1/p" <<<"$badging" | head -1)" \
 && minsdk="$(sed -n "s/^minSdkVersion:'\([0-9]*\)'.*/\1/p" <<<"$badging" | head -1)" \
 && printf '{"package":"%s","version_name":"%s","version_code":%s,"min_sdk":%s,"built_at":"%s"}\n' \
        "$pkg" "$vname" "${vcode:-null}" "${minsdk:-null}" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > /out/android.json \
 && cat /out/android.json

# ---- 2b) alternative: no Android app in this image -----------------------------------------------
FROM python:3.13-slim AS android-none
RUN mkdir -p /out

# the stage that is copied into the final image (chosen with --build-arg ANDROID_STAGE=...)
FROM ${ANDROID_STAGE} AS android-out

# ---- 3) the API image, with the built apps next to it ---------------------------------------------
FROM python:3.13-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 MEDLEAKCHECK_DATA_DIR=/data
WORKDIR /srv
COPY backend/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY backend/app ./app
COPY --from=frontend /work/dist/web/browser ./static/web
COPY --from=frontend /work/dist/dashboard/browser ./static/console
COPY --from=android-out /out/ ./static/downloads/
VOLUME /data
EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--proxy-headers", "--forwarded-allow-ips", "*"]
