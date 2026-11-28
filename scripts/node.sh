#!/usr/bin/env bash
# Run a command inside a Node container as the current user, with the frontend/ folder mounted at /work.
#   scripts/node.sh npx ng build web
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
IMAGE="${NODE_IMAGE:-node:22.23.2-slim}"
exec docker run --rm ${NODE_TTY:+-t} --user "$(id -u):$(id -g)" \
  -e HOME=/tmp -e npm_config_cache=/work/.npm-cache -e NG_CLI_ANALYTICS=false -e CI=1 \
  --network host \
  -v "$ROOT/frontend":/work -w /work "$IMAGE" "$@"
