-- order_db performance indexes. Run the k6 baseline BEFORE applying.
--   docker compose exec -T postgres psql -U postgres -d order_db < scripts/sql/order_indexes.sql
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_user_created
    ON orders (user_id, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_status_created
    ON orders (status, created_at);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_order_items_type_item_order
    ON order_items (item_type, item_id, order_id) INCLUDE (quantity, subtotal_amount);

ANALYZE orders;
ANALYZE order_items;
