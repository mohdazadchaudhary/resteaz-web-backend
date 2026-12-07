package com.restaurant.backend.dto;

import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.service.routing.RoutePoint;

/**
 * Request for a standalone route preview between two coordinates.
 */
public record RouteRequest(Double originLatitude, Double originLongitude,
                           Double destinationLatitude, Double destinationLongitude,
                           RoutePreference preference) {

    public RoutePoint origin() {
        return point(originLatitude, originLongitude, "Origin");
    }

    public RoutePoint destination() {
        return point(destinationLatitude, destinationLongitude, "Destination");
    }

    public RoutePreference preferenceOrDefault() {
        return preference == null ? RoutePreference.SHORTEST_DISTANCE : preference;
    }

    private static RoutePoint point(Double latitude, Double longitude, String label) {
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException(label + " latitude and longitude are required");
        }
        return new RoutePoint(latitude, longitude);
    }
}
