package com.restaurant.backend.entity;

/**
 * Lifecycle of a delivery. Transitions are enforced by DeliveryService.
 */
public enum DeliveryStatus {
    PENDING,
    ASSIGNED,
    EN_ROUTE,
    PICKED_UP,
    DELIVERED,
    CANCELLED;

    public boolean canTransitionTo(DeliveryStatus next) {
        if (next == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> next == ASSIGNED || next == CANCELLED;
            case ASSIGNED -> next == EN_ROUTE || next == CANCELLED;
            case EN_ROUTE -> next == PICKED_UP || next == CANCELLED;
            case PICKED_UP -> next == DELIVERED || next == CANCELLED;
            case DELIVERED, CANCELLED -> false;
        };
    }

    public boolean isActive() {
        return this != DELIVERED && this != CANCELLED;
    }
}
