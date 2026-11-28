# MedLeakCheck Record (Android)

Health-record app in the style of the German ePA, built with Kotlin and Jetpack Compose. It is one of the three
clients of the MedLeakCheck demo backend (`../backend`, FastAPI):

* browse your (synthetic) health record and see which records have **leaked**;
* see your **privacy report**: exposure index, timeline, leaks, linkage of pseudonymised leaks, recommended actions;
* **give informed consent to medical research** in three steps, with a risk evaluation that combines *what the study asks for* with
  *what has already leaked* (see `../docs/DESIGN.md`, section 2 for the risk model and section 4.3 for the UX).

Everything is synthetic and the whole system is hypothetical: the point is the user interface and the interaction model.

| | |
|---|---|
| Package / label | `org.medleakcheck.record` / "MedLeakCheck Record" |
| Stack | Kotlin 2.0.21, Compose BOM 2024.10.01 (Material 3), Navigation-Compose 2.8, OkHttp 4.12, kotlinx-serialization 1.7, AGP 8.7.3, Gradle 8.9, JDK 17 |
| SDK | minSdk 26, compileSdk / targetSdk 35 |
| Build | Docker only, nothing is installed on the host |

## Build (Docker only)

The host needs nothing but Docker. The build image (`Dockerfile`: JDK 17 + Android SDK 35) is self-contained.

```bash
cd android
./build-apk.sh                 # image + JVM unit tests + Android lint + debug APK
./build-apk.sh fast            # APK only
SCREENSHOTS=1 ./build-apk.sh   # additionally renders the main screens to docs/screenshots/*.png (Paparazzi)
```

Result: **`dist/medleakcheck-record-debug.apk`**, owned by you (the container runs as root and `chown`s its outputs back).
The Gradle distribution and dependency cache live in the named docker volume `medleakcheck-gradle-cache`, so rebuilds take about a minute
(`docker volume rm medleakcheck-gradle-cache` starts from scratch).

The Gradle wrapper (`gradlew`, `gradle/wrapper`) is committed; it was generated without a host Gradle:
`docker run --rm -v "$PWD":/w -w /w gradle:8.9-jdk17 gradle wrapper --gradle-version 8.9`.

## Run the backend, install the app

```bash
cd ..                          # repository root
docker compose up --build      # API on http://localhost:8000 (also: Check on :8080, Console on :8081)
```

```bash
adb install -r dist/medleakcheck-record-debug.apk
```

The server address is stored in the app and can be changed on the login screen and under **Settings** (gear icon):

| Where the app runs | Server address |
|---|---|
| Public server (default of a fresh install) | `https://medleakcheck.trustworthy6g.net` |
| Android emulator, local backend | `http://10.0.2.2:8000` (the emulator's alias for the host's localhost) |
| Physical phone on the same Wi-Fi / LAN | `http://<host-ip>:8000`, e.g. `http://192.168.1.20:8000`; the host firewall must allow port 8000 |
| Phone via USB | `adb reverse tcp:8000 tcp:8000`, then `http://localhost:8000` |

The app talks plain HTTP (`usesCleartextTraffic` + `network_security_config.xml`, commented as demo-only). A real health app would use TLS.

### Server behind HTTP Basic auth

If the server, or the reverse proxy in front of it, protects the site with Basic auth (e.g. Apache `AuthType Basic`), enter the credentials under
**Server address → Change → Server login (optional)**, on the sign-in screen or in Settings. Leave the username empty for a server without it.

* The credentials are sent as `Authorization: Basic …` with every request to the configured server host, also after a redirect on that host
  (http → https), and never to another host. They are stored in the app's private preferences like the token (demo level).
* The sign-in token travels in its own header, `X-Session-Token`, because `Authorization` belongs to Basic auth. The backend accepts both.
* A `401` that challenges for Basic is not a session problem: the app stays signed in and shows "The server asks for a username and password";
  on the sign-in screen the server settings open by themselves.
* `./live-check.sh <url>` with `MEDLEAKCHECK_LIVE_USER` / `MEDLEAKCHECK_LIVE_PASSWORD` exported checks such a server end to end.

## Demo script (about 5 minutes, `../docs/DESIGN.md` section 5)

1. Sign in as **Lena Hoffmann** (PIN: any 4 digits, demo hint `1234`). Home shows a *Very high* leak status (3 leaks, index 96).
2. **Research -> Studies -> DIAB-NET**: the risk chip says *Very high* ("would be Moderate without your leaks").
   **Review data request** -> step 1 (switch optional items on, change granularity, watch the sticky gauge re-evaluate) -> step 2
   ("without your leaks 26" vs "with your leaks 100", drivers that name the leaks, suggestions: tap **Apply** on *place of residence: federal state only*
   and watch the score fall) -> step 3 (two confirmations for high / very high risk, simulated fingerprint / PIN, **Give consent**).
   Lena already has an active DIAB-NET consent in the seed data, so use another study or withdraw first (the app answers 409 with a friendly message otherwise).
3. In the **Console** (`:8081`) open **Jonas Krueger**, mark his lab results as leaked in *LabNord Diagnostics exposed storage bucket*.
4. In the app sign in as **Jonas** (before step 3, so you can watch it happen): within ~20 s a snackbar announces the new alert (bell badge) and the
   DIAB-NET chip in **Studies** jumps from *Moderate* to a much higher level; a consent that the new leak affects shows an arrow up and a red warning in
   **My consents**. Tapping the alert opens the incident in **Privacy**.
5. Retract the exposure in the Console: everything returns to normal on the next poll.

## What is where

```
android/
  build-apk.sh, live-check.sh, Dockerfile, gradlew, gradle/        build + tooling
  dist/medleakcheck-record-debug.apk                                  build output
  docs/screenshots/*.png                                           rendered with SCREENSHOTS=1 (Paparazzi)
  app/src/main/java/org/medleakcheck/record/
    MainActivity.kt, MedLeakCheckApp.kt, AppContainer.kt              single activity, hand-rolled DI
    data/                                                          OkHttp ApiClient, RecordRepository (interface + remote impl), SessionStore
    data/model/                                                    kotlinx-serialization DTOs of docs/openapi.json (snake_case -> camelCase)
    domain/                                                        pure logic: RiskLevel, ConsentSelections, RecordGrouping, Alerts, Formatting
    ui/theme/                                                      Material 3 light + dark theme, risk colours
    ui/components/                                                 RiskGauge, RiskChip, sensitivity / leaked chips, state views, PIN dialog ...
    ui/navigation/                                                 routes, bottom bar, NavHost, snackbars, lifecycle (resume / polling)
    ui/screens/{login,home,record,research,consent,privacy,alerts,settings,main}
  app/src/test/                                                    JVM unit tests (+ samples copied from ../docs/samples)
  app/src/screenshotTest/                                          Paparazzi snapshot tests (only compiled with -Pscreenshots)
```

Architecture in one paragraph: single activity, Navigation-Compose, `StateFlow` ViewModels. The activity-scoped `MainViewModel` owns the data shared by
the main tabs (exposure, records, studies, consents, alerts, lazily loaded per-study risk), refreshes on `ON_RESUME`, and polls alerts, exposure and
consents every 20 s while the app is in the foreground; when the leak state changes it invalidates the cached study risks (the "risk epoch"). The consent
flow has its own `ConsentFlowViewModel` scoped to the navigation entry, so all three steps keep their state. Screens are split into a thin
ViewModel-aware wrapper and a stateless `...Content` composable (which is what the screenshot tests render). Every list has explicit loading / error
(with Retry) / empty states (`Resource<T>` + `ResourceContent`); an HTTP 401 anywhere signs the user out. All user-visible strings are in `strings.xml`.

## Tests and checks

| What | How | Covers |
|---|---|---|
| JVM unit tests (76, 4 are the live check) | run by `build-apk.sh`, or `./gradlew testDebugUnitTest` in the image | every sample in `docs/samples` decodes; request bodies; risk-level mapping; `ConsentSelections` (required items cannot be switched off, only allowed levels, suggestions, validation); record grouping; alert logic; `ApiClient` against MockWebServer (headers, 401 / 409 / 422 / 500 / network / parse errors); `ConsentFlowViewModel` (debounce, stale answers, has-data rule, step navigation, improvements, 409 / 422); `MainViewModel` (poll, new-alert event, risk epoch, sign-out) |
| Android lint | run by `build-apk.sh` | 0 errors (warnings: newer library versions available, pluralisation hints) |
| Live backend check | `./live-check.sh [url] [write]` | the app's own `ApiClient`, DTOs and request builder against a real backend: login, exposure, records, alerts, consents and `evaluate` (minimum request, all items, hand-made selection, every suggestion applied) for all 12 personas x 6 studies, plus 401 / 422 / 404. `write` additionally gives, repeats (409) and withdraws a consent for Jonas and marks alerts read: **point that at a throw-away backend**, for example `docker run --rm -p 8010:8000 -e MEDLEAKCHECK_DATA_DIR= medleakcheck-backend` |
| Screenshots | `SCREENSHOTS=1 ./build-apk.sh` | login, home, record, studies, study detail, consent steps 1-3 (two scroll positions each for the long ones), my consents, privacy (three scroll positions), alerts, dark mode, launcher icon |

## Known limitations

* No emulator or device was available while building (no KVM): the APK compiles, lints clean and its screens render in Paparazzi, but it was **not run on a device**.
  The network layer is verified against the live backend through the JVM live check, the UI logic through ViewModel tests.
* Dialogs (PIN / confirmation, withdraw), bottom sheets (record detail, settings) and the snackbar are not covered by the screenshot tests.
* The PIN and the "fingerprint" are simulated: any four digits (or the button) confirm. No real biometric prompt.
* The token and server address are stored in plain `SharedPreferences` (demo). Cleartext HTTP is enabled on purpose.
* English only. TalkBack semantics are set on the custom components (gauge, chips, stepper, timeline) but the app has not been audited with a screen reader.
* The debug APK is not minified (about 11 MB). No release signing configuration.
* The risk numbers are the backend's illustrative heuristic, not a validated assessment.
