-- Delivery and pickup fulfilment for orders.
ALTER TABLE orders ADD COLUMN IF NOT EXISTS fulfilment VARCHAR(16);
UPDATE orders SET fulfilment = 'DINE_IN' WHERE fulfilment IS NULL;
ALTER TABLE orders ALTER COLUMN fulfilment SET DEFAULT 'DINE_IN';
ALTER TABLE orders ALTER COLUMN fulfilment SET NOT NULL;

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_fulfilment_check;
ALTER TABLE orders ADD CONSTRAINT orders_fulfilment_check
    CHECK (fulfilment IN ('DINE_IN', 'DELIVERY', 'PICKUP'));

ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_address VARCHAR(500);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_latitude DOUBLE PRECISION;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_longitude DOUBLE PRECISION;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_fee NUMERIC(10, 2);

-- Delivery and pickup orders do not have a table.
ALTER TABLE orders ALTER COLUMN table_id DROP NOT NULL;
