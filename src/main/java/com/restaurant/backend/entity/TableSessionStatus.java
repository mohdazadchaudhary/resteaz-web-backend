package com.restaurant.backend.entity;

/**
 * Lifecycle of a table session: customers order against one open session until
 * the bill is settled and the table is freed.
 */
public enum TableSessionStatus {
    OPEN,
    BILL_REQUESTED,
    SETTLED,
    CANCELLED;

    public boolean isActive() {
        return this == OPEN || this == BILL_REQUESTED;
    }
}
