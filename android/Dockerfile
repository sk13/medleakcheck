# Self-contained build image for MedLeakCheck Record (Android, Kotlin + Jetpack Compose).
# Nothing from the host is needed except Docker: JDK 17 + Android SDK command-line tools + platform 35.
# The Gradle distribution and dependency cache live in a named docker volume (see build-apk.sh).
FROM eclipse-temurin:17-jdk-jammy

ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    DEBIAN_FRONTEND=noninteractive

# curl/unzip: fetch the SDK; libfreetype6 + fontconfig + a font: needed by Paparazzi's layoutlib (screenshot tests).
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl unzip ca-certificates libfreetype6 fontconfig fonts-dejavu-core \
 && rm -rf /var/lib/apt/lists/*

ARG CMDLINE_TOOLS_VERSION=11076708
RUN mkdir -p "$ANDROID_HOME/cmdline-tools" \
 && curl -fsSL -o /tmp/cmdline-tools.zip \
      "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip" \
 && unzip -q /tmp/cmdline-tools.zip -d "$ANDROID_HOME/cmdline-tools" \
 && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" \
 && rm /tmp/cmdline-tools.zip

ENV PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/35.0.0:$PATH"

RUN yes | sdkmanager --licenses > /dev/null \
 && sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"

WORKDIR /project
