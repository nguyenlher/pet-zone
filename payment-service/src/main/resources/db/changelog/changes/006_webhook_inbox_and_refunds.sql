-- Liquibase formatted SQL
-- ChangeSet: 006_webhook_inbox_and_refunds
-- Author: petzone

CREATE TABLE IF NOT EXISTS webhook_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID,
    gateway_code VARCHAR(50) NOT NULL,
    gateway_event_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(50),
    raw_payload_masked JSONB NOT NULL,
    processing_status VARCHAR(40) NOT NULL,
    error_message TEXT,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMPTZ,

    CONSTRAINT fk_webhook_payment FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT,
    CONSTRAINT uq_gateway_event UNIQUE (gateway_code, gateway_event_id)
);

CREATE INDEX IF NOT EXISTS idx_webhook_events_status ON webhook_events(processing_status);
CREATE INDEX IF NOT EXISTS idx_webhook_events_received_at ON webhook_events(received_at DESC);

CREATE TABLE IF NOT EXISTS refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    refund_amount NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'VND',
    refund_channel VARCHAR(30) NOT NULL DEFAULT 'GATEWAY_API',
    gateway_refund_id VARCHAR(100),
    status VARCHAR(30) NOT NULL,
    reason TEXT,
    requested_by VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT,
    CONSTRAINT uq_refund_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_refund_amount CHECK (refund_amount > 0)
);

CREATE INDEX IF NOT EXISTS idx_refunds_payment_id ON refunds(payment_id);

