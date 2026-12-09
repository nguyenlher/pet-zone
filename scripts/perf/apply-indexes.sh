#!/usr/bin/env bash
# Áp index hiệu năng cho PetZone (pet_db, order_db, payment_db, user_db).
# Chạy trên dev/staging trước. Không chạy trực tiếp lên production khi chưa review.
#
# Cách dùng:
#   CONFIRM=yes bash scripts/perf/apply-indexes.sh
#
# Biến môi trường tuỳ chọn:
#   PG_CONTAINER=postgres   # tên container Postgres
#   PG_USER=postgres        # user Postgres

set -euo pipefail

if [[ "${CONFIRM:-}" != "yes" ]]; then
  cat <<'EOF'
CẢNH BÁO: script sẽ tạo index trên các database:
  - pet_db
  - order_db
  - payment_db
  - user_db

Chạy lại với xác nhận:
  CONFIRM=yes bash scripts/perf/apply-indexes.sh
EOF
  exit 1
fi

CONTAINER="${PG_CONTAINER:-postgres}"
PG_USER="${PG_USER:-postgres}"

psql_db() {
  local db="$1"
  if (( $# > 1 )); then shift; fi
  docker exec -i "$CONTAINER" psql -v ON_ERROR_STOP=1 -U "$PG_USER" -d "$db" "$@"
}

echo "==> Kiểm tra container $CONTAINER"
docker exec "$CONTAINER" pg_isready -U "$PG_USER" >/dev/null

echo "==> pet_db"
psql_db pet_db <<'SQL'
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
  ON pets USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_name_lower_trgm
  ON products USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_brand_lower_trgm
  ON products USING gin (lower(brand) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_selling
  ON products (status, sold_count DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_rated
  ON products (status, avg_rating DESC, total_reviews DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_status_created
  ON products (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_category_status_created
  ON products (category, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_pet_type_status_created
  ON products (pet_type_id, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_status_created
  ON pets (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_reservations_status_expired
  ON reservations (status, expired_at);

ANALYZE;
SQL

echo "==> order_db"
psql_db order_db <<'SQL'
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_user_created
  ON orders (user_id, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_status_created_id
  ON orders (status, created_at, id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_order_items_type_item_order
  ON order_items (item_type, item_id, order_id)
  INCLUDE (quantity, subtotal_amount);

ANALYZE;
SQL

echo "==> payment_db"
psql_db payment_db <<'SQL'
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_status_created_amount
  ON payments (status, created_at)
  INCLUDE (amount);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_method_created
  ON payments (payment_method, created_at);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_webhook_events_status_received
  ON webhook_events (processing_status, received_at);

ANALYZE;
SQL

echo "==> user_db"
psql_db user_db <<'SQL'
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_email_lower_trgm
  ON users USING gin (lower(email) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_first_name_lower_trgm
  ON users USING gin (lower(first_name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_last_name_lower_trgm
  ON users USING gin (lower(last_name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_user_favorites_user_created
  ON user_favorites (user_id, created_at DESC);

ANALYZE;
SQL

echo
echo "==> Xong. Kiểm tra index đã được dùng:"
for db in pet_db order_db payment_db user_db; do
  echo
  echo "--- $db ---"
  psql_db "$db" -c "
    SELECT relname AS table_name,
           indexrelname AS index_name,
           idx_scan,
           pg_size_pretty(pg_relation_size(indexrelid)) AS index_size
    FROM pg_stat_user_indexes
    WHERE schemaname = 'public'
    ORDER BY idx_scan ASC, index_size DESC
    LIMIT 15;"
done
