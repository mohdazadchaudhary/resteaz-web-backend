package com.restaurant.backend.controller;

import com.restaurant.backend.service.GeocodingService;
import com.restaurant.backend.service.geocoding.GeocodingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Address search and reverse geocoding used by the delivery address field.
 */
@RestController
@RequestMapping("/api/geocoding")
@CrossOrigin(origins = "*")
public class GeocodingController {

    private final GeocodingService geocodingService;

    public GeocodingController(GeocodingService geocodingService) {
        this.geocodingService = geocodingService;
    }

    @GetMapping("/search")
    public List<GeocodingResult> search(@RequestParam String query,
                                       @RequestParam(required = false) Integer limit) {
        return geocodingService.search(query, limit);
    }

    @GetMapping("/reverse")
    public GeocodingResult reverse(@RequestParam Double latitude,
                                   @RequestParam Double longitude) {
        return geocodingService.reverse(latitude, longitude);
    }
}
