package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoutePreference;

import java.util.List;

/**
 * Result of a routing request. Origin and destination are the requested
 * coordinates; snapped coordinates show the junctions actually used by the
 * road network.
 */
public record RouteResult(RoutePoint origin, RoutePoint destination, RoutePoint snappedOrigin,
                          RoutePoint snappedDestination, RoutePreference preference, String provider,
                          List<RouteLeg> legs, List<RoutePoint> geometry, double distanceMeters,
                          double durationSeconds) {
}
