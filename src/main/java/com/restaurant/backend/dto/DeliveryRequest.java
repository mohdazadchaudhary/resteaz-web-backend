package com.restaurant.backend.dto;

import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.service.routing.RoutePoint;

/**
 * Creates a delivery and immediately plans its route. Either orderId or
 * restaurantId must be supplied; orderId derives the restaurant from the order.
 */
public record DeliveryRequest(Long orderId, Long restaurantId, String destinationAddress,
                              Double destinationLatitude, Double destinationLongitude,
                              RoutePreference routePreference, String courierName,
                              String courierPhone) {

    public RoutePoint destination() {
        if (destinationLatitude == null || destinationLongitude == null) {
            throw new IllegalArgumentException("Destination latitude and longitude are required");
        }
        return new RoutePoint(destinationLatitude, destinationLongitude);
    }

    public RoutePreference preferenceOrDefault() {
        return routePreference == null ? RoutePreference.SHORTEST_DISTANCE : routePreference;
    }
}
