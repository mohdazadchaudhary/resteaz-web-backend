-- Offers and checkout discounts.
CREATE TABLE IF NOT EXISTS offers (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    type VARCHAR(20) NOT NULL,
    value NUMERIC(10, 2) NOT NULL,
    minimum_order_amount NUMERIC(10, 2) NOT NULL DEFAULT 0,
    maximum_discount NUMERIC(10, 2),
    valid_from DATE,
    valid_to DATE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    usage_limit INTEGER,
    used_count INTEGER NOT NULL DEFAULT 0,
    applicable_fulfilment VARCHAR(16),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    CONSTRAINT uk_offers_code UNIQUE (code)
);

CREATE INDEX IF NOT EXISTS idx_offers_active ON offers (active);

ALTER TABLE orders ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(10, 2);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS applied_offer_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_orders_applied_offer ON orders (applied_offer_id);
