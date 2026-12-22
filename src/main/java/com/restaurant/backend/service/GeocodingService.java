package com.restaurant.backend.service;

import com.restaurant.backend.service.geocoding.GeocodingProvider;
import com.restaurant.backend.service.geocoding.GeocodingResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Address search and reverse geocoding for the delivery flow. The map-based
 * coordinate picker remains the fallback when the provider is unavailable.
 */
@Service
public class GeocodingService {

    private final GeocodingProvider geocodingProvider;
    private final boolean enabled;

    public GeocodingService(GeocodingProvider geocodingProvider,
                            @Value("${app.geocoding.enabled:true}") boolean enabled) {
        this.geocodingProvider = geocodingProvider;
        this.enabled = enabled;
    }

    public List<GeocodingResult> search(String query, Integer limit) {
        requireEnabled();
        String trimmed = query == null ? "" : query.trim();
        if (trimmed.length() < 3) {
            throw new IllegalArgumentException(
                    "Enter at least 3 characters to search for an address");
        }
        int safeLimit = limit == null ? 5 : Math.min(Math.max(limit, 1), 10);
        try {
            return geocodingProvider.search(trimmed, safeLimit);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The address search is unavailable. Pick the location on the map instead.",
                    exception);
        }
    }

    public GeocodingResult reverse(Double latitude, Double longitude) {
        requireEnabled();
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("Latitude and longitude are required");
        }
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Coordinates are out of range");
        }
        try {
            return geocodingProvider.reverse(latitude, longitude);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The address lookup is unavailable. Pick the location on the map instead.",
                    exception);
        }
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Geocoding is disabled. Pick the location on the map instead.");
        }
    }
}
