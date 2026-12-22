package com.restaurant.backend.service.geocoding;

/**
 * One geocoding match. Coordinates are WGS-84 decimal degrees.
 */
public record GeocodingResult(String displayName, double latitude, double longitude,
                              String type) {
}
