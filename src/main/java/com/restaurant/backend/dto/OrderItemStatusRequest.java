package com.restaurant.backend.dto;

/**
 * Advances one order line through PENDING -> PREPARING -> READY.
 */
public record OrderItemStatusRequest(String status) {
}
