ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(16) NOT NULL DEFAULT 'COUNTER';

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_status_check;
UPDATE orders SET payment_status = 'PENDING' WHERE payment_status = 'UNPAID';
UPDATE orders SET payment_status = 'SUCCESS' WHERE payment_status = 'PAID';
ALTER TABLE orders ALTER COLUMN payment_status SET DEFAULT 'PENDING';
ALTER TABLE orders ADD CONSTRAINT orders_payment_status_check
    CHECK (payment_status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'));

CREATE TABLE payments (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    amount NUMERIC(10, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    method VARCHAR(16) NOT NULL,
    provider VARCHAR(32) NOT NULL,
    provider_order_id VARCHAR(128),
    provider_payment_id VARCHAR(128),
    provider_signature VARCHAR(256),
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_payments_order_id ON payments(order_id);
