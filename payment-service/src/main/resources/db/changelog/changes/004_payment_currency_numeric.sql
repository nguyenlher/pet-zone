-- Liquibase formatted SQL
-- ChangeSet: 004_payment_currency_numeric
-- Author: petzone

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

ALTER TABLE payments 
    ALTER COLUMN amount TYPE NUMERIC(15, 2),
    ADD COLUMN IF NOT EXISTS currency VARCHAR(10) NOT NULL DEFAULT 'VND',
    ADD COLUMN IF NOT EXISTS total_refunded_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS accumulated_paid_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS overpaid_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS payment_type VARCHAR(30) NOT NULL DEFAULT 'BANK_TRANSFER',
    ADD COLUMN IF NOT EXISTS version INT NOT NULL DEFAULT 0;

UPDATE payments SET payment_type = 'COD' WHERE payment_method = 'COD';
UPDATE payments SET payment_type = 'EWALLET' WHERE payment_method = 'VNPAY';
UPDATE payments SET payment_type = 'BANK_TRANSFER' WHERE payment_method IN ('BANK_TRANSFER', 'SEPAY');

