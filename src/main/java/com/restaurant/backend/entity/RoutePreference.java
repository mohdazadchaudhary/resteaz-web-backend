package com.restaurant.backend.entity;

/**
 * Optimization goal used when planning a delivery route.
 */
public enum RoutePreference {
    /** Minimizes total travelled distance. */
    SHORTEST_DISTANCE,
    /** Minimizes estimated travel time using each road's speed. */
    FASTEST_TIME
}
