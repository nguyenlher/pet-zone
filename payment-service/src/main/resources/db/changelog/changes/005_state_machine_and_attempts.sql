-- Liquibase formatted SQL
-- ChangeSet: 005_state_machine_and_attempts
-- Author: petzone

CREATE TABLE IF NOT EXISTS payment_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID NOT NULL,
    attempt_number INT NOT NULL,
    gateway_code VARCHAR(50) NOT NULL,
    gateway_transaction_id VARCHAR(100),
    payment_url TEXT,
    status VARCHAR(30) NOT NULL,
    expired_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    CONSTRAINT fk_attempts_payment FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT,
    CONSTRAINT uq_payment_attempt UNIQUE (payment_id, attempt_number),
    CONSTRAINT uq_gateway_tx_id UNIQUE (gateway_code, gateway_transaction_id)
);

CREATE INDEX IF NOT EXISTS idx_attempts_payment_id ON payment_attempts(payment_id);
CREATE INDEX IF NOT EXISTS idx_attempts_gateway_tx ON payment_attempts(gateway_code, gateway_transaction_id);

INSERT INTO payment_attempts (id, payment_id, attempt_number, gateway_code, gateway_transaction_id, status, created_at)
SELECT gen_random_uuid(), id, 1, LOWER(payment_method::text), transaction_id, status, created_at
FROM payments
WHERE transaction_id IS NOT NULL
ON CONFLICT DO NOTHING;

