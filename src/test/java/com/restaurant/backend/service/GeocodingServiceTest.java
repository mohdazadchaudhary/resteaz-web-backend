package com.restaurant.backend.service;

import com.restaurant.backend.service.geocoding.GeocodingProvider;
import com.restaurant.backend.service.geocoding.GeocodingResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GeocodingServiceTest {

    private GeocodingProvider provider;
    private GeocodingService geocodingService;
    private final GeocodingResult result =
            new GeocodingResult("MG Road, Bengaluru, Karnataka, India", 12.9756, 77.6068, "road");

    @BeforeEach
    void setUp() {
        provider = mock(GeocodingProvider.class);
        geocodingService = new GeocodingService(provider, true);
    }

    @Test
    void searchTrimsTheQueryAndClampsTheLimit() {
        when(provider.search("MG Road", 10)).thenReturn(List.of(result));

        List<GeocodingResult> results = geocodingService.search("  MG Road  ", 50);

        assertEquals(1, results.size());
        assertEquals(12.9756, results.get(0).latitude(), 0.0001);
        verify(provider).search("MG Road", 10);
    }

    @Test
    void searchDefaultsToFiveResults() {
        when(provider.search("MG Road", 5)).thenReturn(List.of());

        geocodingService.search("MG Road", null);

        verify(provider).search("MG Road", 5);
    }

    @Test
    void rejectsQueriesShorterThanThreeCharacters() {
        assertThrows(IllegalArgumentException.class, () -> geocodingService.search("ab", 5));
        verifyNoInteractions(provider);
    }

    @Test
    void reverseValidatesCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> geocodingService.reverse(91.0, 72.0));
        assertThrows(IllegalArgumentException.class, () -> geocodingService.reverse(null, 72.0));
        verifyNoInteractions(provider);
    }

    @Test
    void providerFailureBecomesServiceUnavailable() {
        when(provider.search(anyString(), anyInt())).thenThrow(new RestClientException("down"));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> geocodingService.search("MG Road", 5));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
    }

    @Test
    void disabledGeocodingReportsServiceUnavailable() {
        GeocodingService disabled = new GeocodingService(provider, false);

        assertThrows(ResponseStatusException.class, () -> disabled.search("MG Road", 5));
        verifyNoInteractions(provider);
    }
}
