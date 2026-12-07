package com.restaurant.backend.service.routing;

/**
 * One maneuver of a planned route. Consecutive road segments with the same
 * road name are merged into a single leg.
 */
public record RouteLeg(int step, String instruction, String roadName, RoutePoint from, RoutePoint to,
                       double distanceMeters, double durationSeconds) {
}
