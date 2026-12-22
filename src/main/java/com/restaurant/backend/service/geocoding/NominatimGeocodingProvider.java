package com.restaurant.backend.service.geocoding;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Arrays;
import java.util.List;

/**
 * OpenStreetMap Nominatim geocoder. Respect its usage policy: a descriptive
 * User-Agent, low request rate and no bulk requests. Self-host or use a
 * commercial provider for production traffic.
 */
@Component
@ConditionalOnProperty(name = "app.geocoding.provider", havingValue = "nominatim", matchIfMissing = true)
public class NominatimGeocodingProvider implements GeocodingProvider {

    private final RestClient restClient;
    private final String userAgent;

    public NominatimGeocodingProvider(
            @Value("${app.geocoding.base-url:https://nominatim.openstreetmap.org}") String baseUrl,
            @Value("${app.geocoding.user-agent:RestEaz-dev/1.0}") String userAgent) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.userAgent = userAgent;
    }

    @Override
    public String getName() {
        return "NOMINATIM";
    }

    @Override
    public List<GeocodingResult> search(String query, int limit) {
        NominatimPlace[] places = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search")
                        .queryParam("q", query)
                        .queryParam("format", "jsonv2")
                        .queryParam("limit", limit)
                        .build())
                .header(HttpHeaders.USER_AGENT, userAgent)
                .retrieve()
                .body(NominatimPlace[].class);
        return places == null
                ? List.of()
                : Arrays.stream(places).map(this::toResult).toList();
    }

    @Override
    public GeocodingResult reverse(double latitude, double longitude) {
        NominatimPlace place = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/reverse")
                        .queryParam("lat", latitude)
                        .queryParam("lon", longitude)
                        .queryParam("format", "jsonv2")
                        .build())
                .header(HttpHeaders.USER_AGENT, userAgent)
                .retrieve()
                .body(NominatimPlace.class);
        return place == null ? null : toResult(place);
    }

    private GeocodingResult toResult(NominatimPlace place) {
        return new GeocodingResult(
                place.display_name(),
                Double.parseDouble(place.lat()),
                Double.parseDouble(place.lon()),
                place.type());
    }

    private record NominatimPlace(Long place_id, String display_name, String lat, String lon,
                                  String type) {
    }
}
