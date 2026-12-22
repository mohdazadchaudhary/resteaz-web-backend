package com.restaurant.backend.service.geocoding;

import java.util.List;

/**
 * Pluggable geocoding backend (Nominatim by default; a commercial or
 * self-hosted provider can replace it).
 */
public interface GeocodingProvider {

    String getName();

    List<GeocodingResult> search(String query, int limit);

    GeocodingResult reverse(double latitude, double longitude);
}
