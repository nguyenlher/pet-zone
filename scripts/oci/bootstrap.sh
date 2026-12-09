#!/usr/bin/env bash
# Bootstrap a fresh Ubuntu/Debian VM for the Pet Zone deploy stack.
#
# What it does (all steps are idempotent):
#   1. installs base tools
#   2. sets the timezone (default Asia/Ho_Chi_Minh)
#   3. installs Docker Engine + Compose plugin from Docker's apt repo
#   4. configures Docker log rotation + live-restore
#   5. adds the login user to the docker group
#   6. applies sysctl tuning for Kafka/Postgres/high connection counts
#   7. optionally creates a swap file (see scripts/oci/setup-swap.sh)
#   8. creates /opt/pet-zone owned by the login user
#
# Usage:
#   sudo bash scripts/oci/bootstrap.sh
#   sudo bash scripts/oci/bootstrap.sh --no-swap
#   sudo bash scripts/oci/bootstrap.sh --swap-size 2G
#   sudo TZ=Asia/Ho_Chi_Minh bash scripts/oci/bootstrap.sh
#
# It does NOT touch SSH config or firewall rules on purpose: on OCI those live
# in the Security List / NSG. Harden SSH manually after confirming key login.
set -euo pipefail

print_help() {
  awk 'NR > 1 && /^set -euo pipefail$/ { exit } NR > 1 { print }' "$0"
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  print_help
  exit 0
fi

if [[ $EUID -ne 0 ]]; then
  echo "[bootstrap] run as root: sudo bash $0" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOGIN_USER="${SUDO_USER:-}"
if [[ -z "$LOGIN_USER" || "$LOGIN_USER" == "root" ]]; then
  for candidate in ubuntu opc debian; do
    if id -u "$candidate" >/dev/null 2>&1; then
      LOGIN_USER="$candidate"
      break
    fi
  done
fi
if [[ -z "$LOGIN_USER" || "$LOGIN_USER" == "root" ]]; then
  echo "[bootstrap] could not detect a non-root login user; set SUDO_USER or run as sudo" >&2
  exit 1
fi

TZ_NAME="${TZ:-Asia/Ho_Chi_Minh}"
DO_SWAP=1
SWAP_SIZE=""

while (($# > 0)); do
  case "$1" in
    --no-swap)
      DO_SWAP=0
      shift
      ;;
    --swap-size)
      if (($# < 2)); then
        echo "[bootstrap] --swap-size needs a value (2G or 2048)" >&2
        exit 2
      fi
      SWAP_SIZE="$2"
      shift 2
      ;;
    --swap-size=*)
      SWAP_SIZE="${1#*=}"
      shift
      ;;
    -h | --help)
      print_help
      exit 0
      ;;
    *)
      echo "[bootstrap] unknown argument: $1" >&2
      exit 2
      ;;
  esac
done

# shellcheck disable=SC1091
. /etc/os-release
case "${ID:-}" in
  ubuntu | debian) ;;
  *)
    echo "[bootstrap] unsupported OS '${ID:-unknown}'. This script targets Ubuntu/Debian." >&2
    echo "[bootstrap] On Oracle Linux use the dnf equivalents or re-image with Ubuntu 24.04." >&2
    exit 1
    ;;
esac

export DEBIAN_FRONTEND=noninteractive
APT_OPTS=(-y -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold)

echo "[bootstrap] updating apt and installing base tools"
apt-get update
apt-get "${APT_OPTS[@]}" install ca-certificates curl gnupg git jq htop ncdu unzip make

if command -v timedatectl >/dev/null 2>&1; then
  echo "[bootstrap] setting timezone to $TZ_NAME"
  timedatectl set-timezone "$TZ_NAME"
fi

echo "[bootstrap] installing Docker Engine + Compose plugin"
install -m 0755 -d /etc/apt/keyrings
curl -fsSL "https://download.docker.com/linux/${ID}/gpg" -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc

ARCH="$(dpkg --print-architecture)"
# shellcheck disable=SC1091
CODENAME="$(. /etc/os-release && echo "${VERSION_CODENAME:-}")"
if [[ -z "$CODENAME" ]]; then
  echo "[bootstrap] cannot detect Debian/Ubuntu codename" >&2
  exit 1
fi

cat >/etc/apt/sources.list.d/docker.list <<EOF
deb [arch=${ARCH} signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/${ID} ${CODENAME} stable
EOF

apt-get update
apt-get "${APT_OPTS[@]}" install docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin

echo "[bootstrap] configuring Docker daemon"
mkdir -p /etc/docker
if [[ -f /etc/docker/daemon.json ]]; then
  cp -a /etc/docker/daemon.json "/etc/docker/daemon.json.bak.$(date +%s)"
  tmp_daemon="$(mktemp)"
  jq '. + {
        "log-driver": "json-file",
        "log-opts": { "max-size": "10m", "max-file": "3" },
        "live-restore": true
      }' /etc/docker/daemon.json >"$tmp_daemon"
  mv "$tmp_daemon" /etc/docker/daemon.json
else
  cat >/etc/docker/daemon.json <<'EOF'
{
  "log-driver": "json-file",
  "log-opts": {
    "max-size": "10m",
    "max-file": "3"
  },
  "live-restore": true
}
EOF
fi

systemctl enable docker
systemctl restart docker

if ! id -nG "$LOGIN_USER" | tr ' ' '\n' | grep -qx docker; then
  echo "[bootstrap] adding $LOGIN_USER to the docker group"
  usermod -aG docker "$LOGIN_USER"
  NEED_RELOGIN=1
else
  NEED_RELOGIN=0
fi

echo "[bootstrap] applying sysctl tuning"
cat >/etc/sysctl.d/99-pet-zone.conf <<'EOF'
# Pet Zone: Kafka + Postgres + many short-lived HTTP connections.
fs.file-max = 2097152
net.core.somaxconn = 65535
net.ipv4.ip_local_port_range = 10240 65000
vm.max_map_count = 262144
EOF
sysctl --system >/dev/null

if ((DO_SWAP == 1)); then
  if [[ -x "$SCRIPT_DIR/setup-swap.sh" || -f "$SCRIPT_DIR/setup-swap.sh" ]]; then
    echo "[bootstrap] configuring swap"
    if [[ -n "$SWAP_SIZE" ]]; then
      bash "$SCRIPT_DIR/setup-swap.sh" "$SWAP_SIZE"
    else
      bash "$SCRIPT_DIR/setup-swap.sh"
    fi
  else
    echo "[bootstrap] warning: $SCRIPT_DIR/setup-swap.sh not found; skipping swap" >&2
  fi
fi

echo "[bootstrap] preparing /opt/pet-zone"
mkdir -p /opt/pet-zone
chown "$LOGIN_USER:$LOGIN_USER" /opt/pet-zone

echo
echo "[bootstrap] done"
echo "  docker:        $(docker --version)"
echo "  compose:       $(docker compose version --short 2>/dev/null || echo unknown)"
echo "  user:          $LOGIN_USER (docker group)"
echo "  deploy dir:    /opt/pet-zone"
free -h
if ((NEED_RELOGIN == 1)); then
  echo
  echo "[bootstrap] log out and back in (or run 'newgrp docker') before using docker without sudo."
fi
echo
echo "Next steps:"
if [[ -d /opt/pet-zone/.git ]]; then
  echo "  cd /opt/pet-zone"
else
  echo "  sudo mkdir -p /opt/pet-zone && sudo chown \"\$USER:\$USER\" /opt/pet-zone"
  echo "  git clone https://github.com/nguyenlher/pet-zone.git /opt/pet-zone"
  echo "  cd /opt/pet-zone"
fi
echo "  cp deploy/.env.example deploy/.env && chmod 600 deploy/.env && nano deploy/.env"
echo "  docker compose -f docker-compose.deploy.yml --env-file deploy/.env pull"
echo "  docker compose -f docker-compose.deploy.yml --env-file deploy/.env up -d --wait --wait-timeout 300"
