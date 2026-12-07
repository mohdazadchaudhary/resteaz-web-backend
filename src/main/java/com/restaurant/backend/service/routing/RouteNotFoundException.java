package com.restaurant.backend.service.routing;

/**
 * Thrown when no path connects the requested origin and destination.
 */
public class RouteNotFoundException extends RuntimeException {

    public RouteNotFoundException(String message) {
        super(message);
    }
}
