package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoutePreference;

/**
 * Pluggable routing backend. The local road-network implementation ships with
 * the app; an external engine (OSRM, GraphHopper, a hosted maps API) can be
 * added behind this interface without changing the delivery APIs.
 */
public interface RoutingProvider {

    String getName();

    RouteResult route(RoutePoint origin, RoutePoint destination, RoutePreference preference);
}
