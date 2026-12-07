package com.restaurant.backend.dto;

/**
 * Advances a delivery to a new status. Courier details may be supplied when
 * assigning or dispatching.
 */
public record DeliveryStatusRequest(String status, String courierName, String courierPhone) {
}
