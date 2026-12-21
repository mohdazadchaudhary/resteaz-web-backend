-- Dine-in table sessions and bill settlement. The orders.table_session_id
-- column and its foreign key are added by Hibernate schema update.
CREATE TABLE IF NOT EXISTS table_sessions (
    id BIGSERIAL PRIMARY KEY,
    table_id BIGINT NOT NULL REFERENCES restaurant_tables(id),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    opened_at TIMESTAMP NOT NULL,
    closed_at TIMESTAMP,
    settled_amount NUMERIC(10, 2),
    settlement_method VARCHAR(16),
    settlement_reference VARCHAR(80)
);

CREATE INDEX IF NOT EXISTS idx_table_sessions_table ON table_sessions (table_id);
CREATE INDEX IF NOT EXISTS idx_table_sessions_status ON table_sessions (status);
