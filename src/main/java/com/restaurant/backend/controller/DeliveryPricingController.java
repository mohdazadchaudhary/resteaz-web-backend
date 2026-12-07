package com.restaurant.backend.controller;

import com.restaurant.backend.dto.DeliveryPricingRequest;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.service.DeliveryPricingService;
import com.restaurant.backend.service.routing.RouteNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Delivery fee quotes for the checkout flow. Fees are always derived from the
 * road-route distance computed by the routing engine.
 */
@RestController
@RequestMapping("/api/delivery-pricing")
@CrossOrigin(origins = "*")
public class DeliveryPricingController {

    private final DeliveryPricingService pricingService;
    private final RestaurantRepository restaurantRepository;

    public DeliveryPricingController(DeliveryPricingService pricingService,
                                     RestaurantRepository restaurantRepository) {
        this.pricingService = pricingService;
        this.restaurantRepository = restaurantRepository;
    }

    @PostMapping("/quote")
    public ResponseEntity<?> quote(@RequestBody(required = false) DeliveryPricingRequest request) {
        try {
            if (request == null || request.restaurantId() == null) {
                throw new IllegalArgumentException("restaurantId is required");
            }
            Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Restaurant not found with id: " + request.restaurantId()));
            if (!restaurant.isActive()) {
                throw new IllegalArgumentException("Restaurant is not active");
            }
            return ResponseEntity.ok(
                    pricingService.quote(restaurant, request.destination(), request.orderSubtotal()));
        } catch (RouteNotFoundException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
        }
    }
}
