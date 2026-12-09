#!/usr/bin/env bash
# Configure a swap file for a small Pet Zone VM.
#
# Idempotent: if /swapfile is already active with a similar size, it does nothing.
#
# Usage:
#   sudo bash scripts/oci/setup-swap.sh                # auto size (2-4 GB)
#   sudo bash scripts/oci/setup-swap.sh 4G             # explicit 4 GB
#   sudo bash scripts/oci/setup-swap.sh 4096           # size in MB
#   sudo bash scripts/oci/setup-swap.sh 4G --force     # recreate even if active
#   SWAPFILE=/swap2 sudo bash scripts/oci/setup-swap.sh 2G
#
# Auto sizing: half of RAM, clamped to 2-4 GB. On a 12 GB A1 that is 4 GB.
set -euo pipefail

SWAPFILE="${SWAPFILE:-/swapfile}"
FORCE=0
SIZE_ARG=""

for arg in "$@"; do
  case "$arg" in
    --force)
      FORCE=1
      ;;
    --swapfile=*)
      SWAPFILE="${arg#*=}"
      ;;
    [0-9]*[Gg] | [0-9]*)
      SIZE_ARG="$arg"
      ;;
    *)
      echo "[swap] unknown argument: $arg" >&2
      exit 2
      ;;
  esac
done

if [[ $EUID -ne 0 ]]; then
  echo "[swap] run as root: sudo bash $0 ${SIZE_ARG:-}" >&2
  exit 1
fi

if [[ ! "$SWAPFILE" = /* ]]; then
  echo "[swap] SWAPFILE must be an absolute path: $SWAPFILE" >&2
  exit 2
fi

ram_mb=$(awk '/^MemTotal:/ { print int($2 / 1024) }' /proc/meminfo)

to_mb() {
  local value="$1"
  if [[ "$value" =~ ^([0-9]+)[Gg]$ ]]; then
    echo $((BASH_REMATCH[1] * 1024))
  elif [[ "$value" =~ ^([0-9]+)$ ]]; then
    echo "$value"
  else
    echo "invalid size: $value (use 4G or 4096)" >&2
    exit 2
  fi
}

if [[ -n "$SIZE_ARG" ]]; then
  swap_mb=$(to_mb "$SIZE_ARG")
else
  swap_mb=$((ram_mb / 2))
  if ((swap_mb < 2048)); then
    swap_mb=2048
  fi
  if ((swap_mb > 4096)); then
    swap_mb=4096
  fi
fi

if ((swap_mb < 512)); then
  echo "[swap] refusing to create less than 512 MB" >&2
  exit 2
fi

current_mb=0
if [[ -f "$SWAPFILE" ]]; then
  current_mb=$(du -m "$SWAPFILE" | cut -f1)
fi

if swapon --show=NAME --noheadings 2>/dev/null | grep -qx "$SWAPFILE"; then
  if ((FORCE == 0)) && ((current_mb >= swap_mb - 64)); then
    echo "[swap] $SWAPFILE is already active (${current_mb} MB); nothing to do."
    swapon --show
    exit 0
  fi
  echo "[swap] disabling existing $SWAPFILE (${current_mb} MB)"
  swapoff "$SWAPFILE"
fi

if [[ -f "$SWAPFILE" ]]; then
  if ((FORCE == 1)) || ((current_mb != swap_mb)); then
    echo "[swap] removing old $SWAPFILE (${current_mb} MB)"
    rm -f "$SWAPFILE"
  fi
fi

if [[ ! -f "$SWAPFILE" ]]; then
  echo "[swap] creating ${swap_mb} MB swap file at $SWAPFILE"
  if ! fallocate -l "${swap_mb}M" "$SWAPFILE" 2>/dev/null; then
    echo "[swap] fallocate not supported here, falling back to dd"
    dd if=/dev/zero of="$SWAPFILE" bs=1M count="$swap_mb" status=progress
  fi
  chmod 600 "$SWAPFILE"
  mkswap "$SWAPFILE" >/dev/null
fi

swapon "$SWAPFILE"

if ! grep -qE "^${SWAPFILE//\//\\/}[[:space:]]" /etc/fstab; then
  echo "$SWAPFILE none swap sw 0 0" >>/etc/fstab
fi

cat >/etc/sysctl.d/99-pet-zone-swap.conf <<'EOF'
# Keep swap as an emergency buffer, not as regular memory.
vm.swappiness = 10
vm.vfs_cache_pressure = 50
EOF
sysctl --system >/dev/null

echo "[swap] done"
swapon --show
free -h
