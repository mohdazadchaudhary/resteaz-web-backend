package com.restaurant.backend.dto;

import com.restaurant.backend.service.routing.RoutePoint;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Delivery snapshot including the planned route and ETA.
 */
public record DeliveryResponse(Long id, Long orderId, Long restaurantId,
                               String destinationAddress, double destinationLatitude,
                               double destinationLongitude, String status,
                               String routePreference, String routingProvider,
                               double plannedDistanceMeters, double estimatedDurationSeconds,
                               double estimatedMinutes, String courierName, String courierPhone,
                               List<RoutePoint> geometry, LocalDateTime createdAt,
                               LocalDateTime updatedAt, LocalDateTime dispatchedAt,
                               LocalDateTime deliveredAt) {
}
