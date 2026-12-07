package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.Restaurant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the pickup coordinate of a restaurant. Uses the restaurant's
 * configured coordinates when present and falls back to the application
 * default origin otherwise.
 */
@Component
public class RestaurantPickupPointResolver {

    private final double defaultLatitude;
    private final double defaultLongitude;

    public RestaurantPickupPointResolver(
            @Value("${app.delivery.default-origin-latitude:12.9716}") double defaultLatitude,
            @Value("${app.delivery.default-origin-longitude:77.5946}") double defaultLongitude) {
        this.defaultLatitude = defaultLatitude;
        this.defaultLongitude = defaultLongitude;
    }

    public RoutePoint resolve(Restaurant restaurant) {
        if (restaurant == null) {
            throw new IllegalArgumentException("Restaurant is required to resolve a pickup point");
        }
        if (restaurant.getLatitude() != null && restaurant.getLongitude() != null) {
            return new RoutePoint(restaurant.getLatitude(), restaurant.getLongitude());
        }
        return new RoutePoint(defaultLatitude, defaultLongitude);
    }
}
