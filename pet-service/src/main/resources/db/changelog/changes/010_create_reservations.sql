-- ============================================
-- CREATE RESERVATIONS TABLE FOR IDEMPOTENCY & ORPHANED RECONCILIATION
-- ============================================
CREATE TABLE IF NOT EXISTS reservations (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    item_type VARCHAR(20) NOT NULL,
    item_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expired_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_reservation_order_item UNIQUE (order_id, item_type, item_id)
);

CREATE INDEX IF NOT EXISTS idx_reservations_status_expired ON reservations(status, expired_at);
CREATE INDEX IF NOT EXISTS idx_reservations_order_id ON reservations(order_id);
