#!/usr/bin/env bash
set -euo pipefail

frontend_dir="$(cd "$(dirname "$0")" && pwd)"

if [[ -z "${API_BASE_URL:-}" ]]; then
  echo "API_BASE_URL must point to the deployed backend URL." >&2
  exit 1
fi
if [[ ! "$API_BASE_URL" =~ ^https://[A-Za-z0-9.-]+(:[0-9]+)?/?$ ]]; then
  echo "API_BASE_URL must be an HTTPS origin, for example https://powerbank-api.onrender.com" >&2
  exit 1
fi

api_origin="${API_BASE_URL%/}"
printf "VITE_API_BASE_URL=%s\n" "$api_origin" > "$frontend_dir/.env.production.local"
cd "$frontend_dir"
npm ci
npm run build
cp "$frontend_dir/dist/index.html" "$frontend_dir/dist/404.html"
