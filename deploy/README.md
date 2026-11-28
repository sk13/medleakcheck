# Running MedLeakCheck as ONE container, without nginx (e.g. behind Apache)

The default `docker compose up` starts three containers: the Python backend plus two nginx containers that serve the Angular apps
and proxy `/api`. This alternative needs **a single container**: the Python backend serves the built Angular apps itself, and the image
also **builds the Android app** and offers it for download.

```
                              ┌────────────────────── one container ───────────────────────┐
Browser / Android ─► (Apache) ─►  /          web app (MedLeakCheck)                          │
                              │  /console/   Console (staff)                                │
                              │  /api, /docs the API                                        │
                              │  /downloads/medleakcheck-record.apk   the Android app       │
                              └─────────────────────────────────────────────────────────────┘
```

```bash
scripts/run-without-nginx.sh                 # build + start on 127.0.0.1:8000, render the Apache vhost
scripts/run-without-nginx.sh --bind 0.0.0.0  # reachable directly: http://<host>:8000  (quick demo on a trusted network)
scripts/run-without-nginx.sh --no-android    # leave the Android app out (skips the long first build)
```

| What the script does | |
|---|---|
| `deploy/Dockerfile` | multi-stage image: builds both Angular apps (the Console with `--base-href /console/`) **and the Android app** (Gradle in a JDK 17 + Android SDK 35 stage), copies them next to the API |
| `deploy/docker-compose.app.yml` | the single `app` container, published on loopback by default, data in the volume `medleakcheck-app_medleakcheck-data` |
| `deploy/.env` | created once with a **private token secret** (the default secret is public, it is in the repository); git-ignored, mode 600 |
| `deploy/apache/generated/medleakcheck.conf` | an Apache virtual host with ONE `ProxyPass /` upstream, rendered from `deploy/apache/*.conf.in` |

Other commands: `apache` (re-render the vhost only), `down`, `logs`, `status`. All options: `scripts/run-without-nginx.sh --help`.
Only Docker is needed (the Angular build runs inside `docker build`). Nothing is installed or copied into `/etc/apache2` automatically.

## How the container serves the apps
FastAPI mounts the built apps after the API routes (`backend/app/static.py`): `/` is the web app, `/console/` the Console, and both fall
back to `index.html` for deep links and reloads (`/results`, `/console/people/P-1001`). Unknown `/api/...` paths stay JSON 404s, missing
files are 404s, hashed assets are cached for a week, `index.html` is never cached, responses are gzipped.

Settings (environment of the container): `MEDLEAKCHECK_SECRET` (token secret), `MEDLEAKCHECK_ADMIN=off` (see below),
`MEDLEAKCHECK_STATIC_DIR` (where the built apps and `downloads/` are; default `/srv/static`).

## The Android app in the container
The Android stage builds `android/` with `./gradlew assembleDebug` and puts the APK plus a small `android.json` (package, version, minSdk,
build time) into `static/downloads/`. The backend offers it as:

| | |
|---|---|
| `GET /downloads/medleakcheck-record.apk` | the APK as an attachment (uncompressed, with `Content-Length`, `Range` and `HEAD` support) |
| `GET /api/app/android` | `{available, version_name, size_bytes, sha256, min_sdk, ...}`; `available: false` if the image has no APK |

The web app uses that endpoint: when the APK is available it shows a **📱 Get the app** button in the header, a **Download the Android app** button on
the landing page and a **Get the app** page (`/app`) with version, size, SHA-256 and install steps, including the server address to enter in the app
(the site's own URL). Without an APK the buttons are hidden and `/app` explains why (this is the case in the default nginx stack).

* **First build is slow** (several minutes): the Android SDK and the Gradle dependencies are downloaded. Later builds reuse the BuildKit cache
  (cache id `medleakcheck-gradle`) and take about a minute for the Android stage. `--no-android` skips the stage completely.
* **The APK is debug-signed**: fine for a demo (Android asks the user to allow installing from the browser), not for a store release.
* The app's default server address is `https://medleakcheck.trustworthy6g.net` (the `DEFAULT_SERVER_URL` constant in
  `android/.../data/SessionStore.kt`). When you host the site under another name, users of the downloaded app enter its URL once on the
  sign-in screen (shown on the download page). A local backend works too, e.g. `http://10.0.2.2:8000` in the emulator.

## Two ways to run it

**Staff + public in one place (default).** The Console UI and the staff API (`/api/admin/*`) have no login of their own. The generated
vhost therefore protects `/console` and `/api/admin` with **Apache Basic auth** (one realm for both, so the browser logs in once).

**Whole site behind Basic auth (a closed demo).** Protect `/` instead of only the staff paths: replace the `LocationMatch` block of the vhost
by `<Location "/"> … </Location>` with the same `AuthType Basic` lines. Everything keeps working:

* The browser asks for the password once and then sends it with every request, including the web app's API calls.
* The apps carry the sign-in token in an **`X-Session-Token`** header (not in `Authorization`, which Basic auth owns); the API accepts both.
* The **Android app** has optional *Server login* fields (username, password) under *Server address → Change* on the sign-in screen and in
  Settings. It sends them as `Authorization: Basic …` with every request to that server only, and the login screen opens those fields when
  the server answers `401 WWW-Authenticate: Basic`. An answer like that never signs the person out (only the API's own token errors do).
* `android/live-check.sh` reads `MEDLEAKCHECK_LIVE_USER` / `MEDLEAKCHECK_LIVE_PASSWORD` for the same purpose.
* The credentials are stored in the app's private preferences, like the token (demo level; a real app would use the Android Keystore).

**Public "check only" instance:** `scripts/run-without-nginx.sh --no-admin` starts the container with `MEDLEAKCHECK_ADMIN=off`: the staff
API and the Console are not even present, and the rendered vhost denies those paths as well. Run staff tooling elsewhere, or on a
separate instance bound to loopback.

## Install the Apache vhost (Debian / Ubuntu names)

```bash
sudo a2enmod proxy proxy_http headers
sudo htpasswd -c /etc/apache2/.htpasswd-medleakcheck staff     # not needed with --no-admin
sudo cp deploy/apache/generated/medleakcheck.conf /etc/apache2/sites-available/
sudo a2ensite medleakcheck && sudo apachectl configtest && sudo systemctl reload apache2
sudo certbot --apache -d medleakcheck.example.org              # TLS (the generated vhost listens on :80)
```
Pass `--host` (ServerName) and `--htpasswd` (password file) to the script to render your real names. Use a host name of its own rather than
a sub-path: both apps assume they live at `/` (the Console at `/console/`).

## Android app
The app already points at `https://medleakcheck.trustworthy6g.net`. For a deployment under a different name, set the server address on the
sign-in screen to its public URL, e.g. `https://medleakcheck.example.org` (or change `DEFAULT_SERVER_URL` and rebuild).

## Updating
`git pull && scripts/run-without-nginx.sh ...` rebuilds the image and recreates the container; the demo data (Docker volume) and
`deploy/.env` are kept. Reset the demo data from the Console (*Settings*).

## Security notes
* Port 8000 is published on `127.0.0.1` by default. With `--bind 0.0.0.0` the Console and `/api/admin/*` are open to everyone who can
  reach the port (there is no login in the container): only do that on a trusted network, or use `--no-admin`.
* Demo sign-in (`/api/demo/personas`, `/api/auth/demo-login`) lets anyone act as any synthetic person. Fine for synthetic data, not for real data.
* Keep `deploy/.env` private.

## Verification
Tested with the container behind a real Apache 2.4 (`httpd:2.4-alpine`, host networking): web app, deep links, `/api`, `/docs`; staff area
401 without and 200 with credentials (also in a browser: after one login the Console's calls to `/api/admin/*` succeed), the relative
`/console` redirect through the proxy, gzip and cache headers; the 11 MB APK downloaded through Apache byte-identical (SHA-256 compared) and
validated with `aapt2` (package, version, minSdk); in `--no-admin` mode the Console and staff API are gone from the container
and denied by Apache. The container tests live in `backend/tests/test_static.py` and `backend/tests/test_app_download.py`.
