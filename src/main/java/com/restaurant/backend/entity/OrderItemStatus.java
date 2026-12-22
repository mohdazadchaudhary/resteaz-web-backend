package com.restaurant.backend.entity;

/**
 * Preparation state of one order line, independent of the order status.
 */
public enum OrderItemStatus {
    PENDING,
    PREPARING,
    READY;

    public boolean canTransitionTo(OrderItemStatus next) {
        if (next == null || next == this) {
            return false;
        }
        return switch (this) {
            case PENDING -> next == PREPARING || next == READY;
            case PREPARING -> next == READY;
            case READY -> false;
        };
    }
}
