-- Per-item kitchen preparation and order priority.
ALTER TABLE order_items ADD COLUMN IF NOT EXISTS status VARCHAR(20);

UPDATE order_items item
SET status = CASE
        WHEN ord.status IN ('READY', 'COMPLETED') THEN 'READY'
        WHEN ord.status = 'PREPARING' THEN 'PREPARING'
        ELSE 'PENDING'
    END
FROM orders ord
WHERE item.order_id = ord.id AND item.status IS NULL;

UPDATE order_items SET status = 'PENDING' WHERE status IS NULL;
ALTER TABLE order_items ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE order_items ALTER COLUMN status SET NOT NULL;

ALTER TABLE orders ADD COLUMN IF NOT EXISTS priority VARCHAR(16);
UPDATE orders SET priority = 'NORMAL' WHERE priority IS NULL;
ALTER TABLE orders ALTER COLUMN priority SET DEFAULT 'NORMAL';
ALTER TABLE orders ALTER COLUMN priority SET NOT NULL;

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_priority_check;
ALTER TABLE orders ADD CONSTRAINT orders_priority_check
    CHECK (priority IN ('NORMAL', 'HIGH', 'URGENT'));

ALTER TABLE order_items DROP CONSTRAINT IF EXISTS order_items_status_check;
ALTER TABLE order_items ADD CONSTRAINT order_items_status_check
    CHECK (status IN ('PENDING', 'PREPARING', 'READY'));
