-- payment_db performance indexes. Run the k6 baseline BEFORE applying.
--   docker compose exec -T postgres psql -U postgres -d payment_db < scripts/sql/payment_indexes.sql
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_status_created_amount
    ON payments (status, created_at) INCLUDE (amount);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_method_created
    ON payments (payment_method, created_at);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_webhook_events_status_received
    ON webhook_events (processing_status, received_at);

ANALYZE payments;
ANALYZE webhook_events;
