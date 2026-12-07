package com.restaurant.backend.dto;

import com.restaurant.backend.service.routing.RoutePoint;

import java.math.BigDecimal;

/**
 * Requests a delivery fee quote for a destination. The restaurant is the
 * pickup origin and the optional orderSubtotal enables subtotal-based
 * discounts.
 */
public record DeliveryPricingRequest(Long restaurantId, Double destinationLatitude,
                                     Double destinationLongitude, BigDecimal orderSubtotal) {

    public RoutePoint destination() {
        if (destinationLatitude == null || destinationLongitude == null) {
            throw new IllegalArgumentException("Destination latitude and longitude are required");
        }
        return new RoutePoint(destinationLatitude, destinationLongitude);
    }
}
