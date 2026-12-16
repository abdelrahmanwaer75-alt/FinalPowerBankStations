#!/usr/bin/env bash
set -euo pipefail

if [[ "$(id -u)" -ne 0 ]]; then
  echo "Run this script with sudo: sudo bash deploy/bootstrap-ubuntu.sh" >&2
  exit 1
fi

apt-get update
apt-get install -y docker.io docker-compose-v2 openssl
systemctl enable --now docker

deploy_user="${SUDO_USER:-}"
if [[ -z "$deploy_user" || "$deploy_user" == "root" ]]; then
  echo "Could not determine the SSH user. Run with sudo from your normal login." >&2
  exit 1
fi

deploy_home="$(getent passwd "$deploy_user" | cut -d: -f6)"
install -d -m 700 -o "$deploy_user" -g "$deploy_user" "$deploy_home/powerbank"

env_file="$deploy_home/powerbank/.env"
if [[ ! -f "$env_file" ]]; then
  umask 077
  cat > "$env_file" <<EOF
DOMAIN=replace-with-your-domain
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 32)
DB_PASSWORD=$(openssl rand -hex 32)
JWT_SECRET=$(openssl rand -hex 32)
MAIL_ENABLED=false
MAILJET_API_KEY=
MAILJET_SECRET_KEY=
MAIL_FROM=
EOF
  chown "$deploy_user:$deploy_user" "$env_file"
  chmod 600 "$env_file"
  echo "Created $env_file with random database and JWT secrets. Edit DOMAIN before the first deploy."
else
  echo "Kept existing $env_file."
fi

usermod -aG docker "$deploy_user"
echo "Docker is ready. Log out and back in for the docker group to take effect."
