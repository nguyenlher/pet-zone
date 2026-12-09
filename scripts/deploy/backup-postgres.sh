#!/usr/bin/env bash
# Dump every Pet Zone database from the running Postgres container.
#
# Usage:
#   POSTGRES_USER=postgres BACKUP_DIR=/var/backups/pet-zone scripts/deploy/backup-postgres.sh
#
# Cron example (daily 03:15):
#   15 3 * * * cd /opt/pet-zone && POSTGRES_USER=postgres /opt/pet-zone/scripts/deploy/backup-postgres.sh >> /var/log/pet-zone-backup.log 2>&1

set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/pet-zone}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-postgres}"
POSTGRES_USER="${POSTGRES_USER:-postgres}"
DATABASES=(
  keycloak_db
  user_db
  pet_db
  order_db
  payment_db
  notification_db
)

mkdir -p "$BACKUP_DIR"
timestamp="$(date +%Y%m%d-%H%M%S)"

for db in "${DATABASES[@]}"; do
  target="$BACKUP_DIR/${db}-${timestamp}.dump"
  echo "Backing up ${db} -> ${target}"
  docker exec "$POSTGRES_CONTAINER" pg_dump -U "$POSTGRES_USER" -Fc "$db" > "$target"
done

find "$BACKUP_DIR" -maxdepth 1 -name '*.dump' -mtime +"$RETENTION_DAYS" -delete

echo "Done. Backups in ${BACKUP_DIR} (retention ${RETENTION_DAYS} days)."
