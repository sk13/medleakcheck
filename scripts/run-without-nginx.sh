#!/usr/bin/env bash
# Build and run MedLeakCheck as ONE container, without nginx.
#
# The container image (deploy/Dockerfile) builds both Angular apps AND the Android app and bundles them with the Python backend,
# which serves everything:
#     /          the web app (MedLeakCheck), with a "Get the app" button
#     /console/  the staff Console
#     /api, /docs   the API
#     /downloads/medleakcheck-record.apk   the Android app (debug-signed)
# Optionally an Apache virtual host for a reverse proxy in front of it is rendered (deploy/apache/generated/).
#
# Usage:  scripts/run-without-nginx.sh [command] [options]
#
# Commands
#   up       (default) build the image (API + both apps), start the container, render the Apache config
#   apache   only re-render the Apache config
#   down     stop the container (demo data is kept in a Docker volume)
#   logs     follow the container logs
#   status   show the container and the API health
#
# Options
#   --port N          port the container is published on                                      [8000]
#   --bind ADDR       address it is published on; 127.0.0.1 = only a reverse proxy on this host [127.0.0.1]
#                     (use 0.0.0.0 to open http://<host>:PORT directly, e.g. for a quick demo on a trusted network)
#   --no-admin        public "check only" instance: no staff API (/api/admin/*) and no Console
#   --no-android      do not build/bundle the Android app (skips its long first build: SDK + Gradle downloads)
#   --host NAME       ServerName in the generated Apache vhost                                   [medleakcheck.example.org]
#   --htpasswd FILE   Basic-auth password file used for /console and /api/admin in the vhost     [/etc/apache2/.htpasswd-medleakcheck]
#   -h, --help        this text
#
# Only Docker is needed (the Angular build runs inside `docker build`). Nothing is installed on the host and the Apache file is
# never installed automatically. See deploy/README.md.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

CMD="up"
PORT="8000"
BIND="127.0.0.1"
ADMIN="on"
ANDROID_STAGE="android-apk"
HOST="medleakcheck.example.org"
HTPASSWD="/etc/apache2/.htpasswd-medleakcheck"

usage() { sed -n '2,/^set -euo/p' "${BASH_SOURCE[0]}" | sed '$d; s/^# \{0,1\}//'; }
die() { echo "error: $*" >&2; exit 1; }
say() { printf '\n\033[1m== %s\033[0m\n' "$*"; }

if [ $# -gt 0 ] && [[ "$1" != -* ]]; then CMD="$1"; shift; fi
while [ $# -gt 0 ]; do
  case "$1" in
    --port)      PORT="${2:?--port needs a number}"; shift 2 ;;
    --bind)      BIND="${2:?--bind needs an address}"; shift 2 ;;
    --no-admin)  ADMIN="off"; shift ;;
    --no-android) ANDROID_STAGE="android-none"; shift ;;
    --host)      HOST="${2:?--host needs a name}"; shift 2 ;;
    --htpasswd)  HTPASSWD="${2:?--htpasswd needs a file}"; shift 2 ;;
    -h|--help)   usage; exit 0 ;;
    *)           usage >&2; die "unknown option: $1" ;;
  esac
done
case "$CMD" in up|apache|down|logs|status) ;; *) usage >&2; die "unknown command: $CMD" ;; esac
[[ "$PORT" =~ ^[0-9]+$ ]] || die "--port must be a number"
command -v docker >/dev/null || die "docker is required"
docker compose version >/dev/null 2>&1 || die "'docker compose' (v2) is required"

# where a reverse proxy on this host reaches the container (a wildcard bind is reached via loopback)
UPSTREAM_ADDR="$BIND"; [ "$BIND" = "0.0.0.0" ] && UPSTREAM_ADDR="127.0.0.1"
UPSTREAM="$UPSTREAM_ADDR:$PORT"

compose() {
  MEDLEAKCHECK_BIND="$BIND" MEDLEAKCHECK_PORT="$PORT" MEDLEAKCHECK_ADMIN="$ADMIN" MEDLEAKCHECK_ANDROID_STAGE="$ANDROID_STAGE" \
    docker compose -f deploy/docker-compose.app.yml "$@"
}

ensure_secret() {
  # tokens are HMAC-signed; the default secret is public (it is in the repository), so create a private one once
  if [ ! -f deploy/.env ]; then
    local secret
    secret="$(head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n')"
    ( umask 077; printf 'MEDLEAKCHECK_SECRET=%s\n' "$secret" > deploy/.env )
    echo "created deploy/.env with a fresh token secret (kept private, git-ignored)"
  fi
}

start() {
  say "Building the image (Angular apps$([ "$ANDROID_STAGE" = android-apk ] && echo " + Android app") + API) and starting the container on $BIND:$PORT"
  [ "$ANDROID_STAGE" = "android-apk" ] && echo "(the first build downloads the Android SDK and Gradle dependencies: several minutes; later builds are cached. Use --no-android to skip)"
  ensure_secret
  compose up -d --build app
  local cid status="starting" i
  cid="$(compose ps -q app)"
  for i in $(seq 1 90); do
    status="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$cid" 2>/dev/null || echo unknown)"
    [ "$status" = "healthy" ] && break
    sleep 1
  done
  [ "$status" = "healthy" ] || { compose logs --tail 30 app; die "container did not become healthy (status: $status)"; }
  echo "container healthy"
}

render_apache() {
  say "Rendering the Apache virtual host"
  local tpl="deploy/apache/medleakcheck.conf.in" gen=deploy/apache/generated
  [ "$ADMIN" = "off" ] && tpl="deploy/apache/medleakcheck-public.conf.in"
  mkdir -p "$gen"
  sed -e "s|@HOST@|$HOST|g" -e "s|@UPSTREAM@|$UPSTREAM|g" -e "s|@HTPASSWD@|$HTPASSWD|g" "$tpl" > "$gen/medleakcheck.conf"
  echo "  $gen/medleakcheck.conf   (from $tpl)"
}

next_steps() {
  local where="http://$UPSTREAM"
  cat <<EOF

$(printf '\033[1m')Done.$(printf '\033[0m') One container serves everything:
  web app   $where/
$([ "$ADMIN" = "off" ] && echo "  (public mode: no Console, no staff API)" || echo "  Console   $where/console/")
  API docs  $where/docs
$([ "$ANDROID_STAGE" = "android-apk" ] && echo "  Android   $where/downloads/medleakcheck-record.apk   (button \"Get the app\" in the web app)" || echo "  (no Android app in this build)")
$([ "$BIND" = "127.0.0.1" ] && echo "Published on loopback only: put a reverse proxy in front, or re-run with --bind 0.0.0.0 for direct access.")

Apache on this host (Debian/Ubuntu names; details in deploy/README.md):
  sudo a2enmod proxy proxy_http headers
$([ "$ADMIN" = "off" ] || echo "  sudo htpasswd -c $HTPASSWD staff")
  sudo cp deploy/apache/generated/medleakcheck.conf /etc/apache2/sites-available/
  sudo a2ensite medleakcheck && sudo apachectl configtest && sudo systemctl reload apache2
  sudo certbot --apache -d $HOST          # TLS (the generated vhost listens on :80)

Android app: set the server address to the public URL, e.g. https://$HOST
EOF
}

case "$CMD" in
  up)      start; render_apache; next_steps ;;
  apache)  render_apache; next_steps ;;
  down)    compose down; echo "container stopped (data volume kept; remove with: docker volume rm medleakcheck-app_medleakcheck-data)" ;;
  logs)    compose logs -f app ;;
  status)  compose ps; curl -fsS "http://$UPSTREAM/api/health" && echo || echo "API not reachable on http://$UPSTREAM" ;;
esac
