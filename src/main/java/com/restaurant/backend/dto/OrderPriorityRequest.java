package com.restaurant.backend.dto;

/**
 * Sets kitchen priority: NORMAL, HIGH or URGENT.
 */
public record OrderPriorityRequest(String priority) {
}
