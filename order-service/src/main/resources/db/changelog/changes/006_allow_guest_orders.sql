-- Liquibase formatted SQL
-- ChangeSet: 006_allow_guest_orders
-- Author: order-service

ALTER TABLE orders ALTER COLUMN user_id DROP NOT NULL;
