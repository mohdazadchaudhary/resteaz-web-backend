package com.restaurant.backend.controller;

import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.service.routing.RestaurantPickupPointResolver;
import com.restaurant.backend.service.routing.RoutePoint;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
@CrossOrigin(origins = "*")
public class RestaurantController {

    private final RestaurantRepository restaurantRepository;
    private final RestaurantPickupPointResolver pickupPointResolver;

    public RestaurantController(RestaurantRepository restaurantRepository,
                                RestaurantPickupPointResolver pickupPointResolver) {
        this.restaurantRepository = restaurantRepository;
        this.pickupPointResolver = pickupPointResolver;
    }

    @GetMapping
    public List<Restaurant> getRestaurants() {
        return restaurantRepository.findAll();
    }

    @PostMapping
    public Restaurant createRestaurant(@RequestBody Restaurant restaurant) {
        return restaurantRepository.save(restaurant);
    }

    @GetMapping("/{id}")
    public Restaurant getRestaurant(@PathVariable Long id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Restaurant not found"));
    }

    /**
     * The coordinate the delivery routing engine uses as the pickup origin for
     * this restaurant (its own coordinates or the configured fallback).
     */
    @GetMapping("/{id}/pickup-point")
    public RoutePoint getPickupPoint(@PathVariable Long id) {
        Restaurant restaurant = restaurantRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Restaurant not found"));
        return pickupPointResolver.resolve(restaurant);
    }

    @PutMapping("/{id}")
    public Restaurant updateRestaurant(@PathVariable Long id, @RequestBody Restaurant request) {
        Restaurant restaurant = restaurantRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Restaurant not found"));
        if (request.getName() == null || request.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant name is required");
        }
        if ((request.getLatitude() == null) != (request.getLongitude() == null)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Latitude and longitude must be provided together");
        }
        restaurant.setName(request.getName().trim());
        restaurant.setAddress(request.getAddress());
        restaurant.setPhone(request.getPhone());
        restaurant.setLatitude(request.getLatitude());
        restaurant.setLongitude(request.getLongitude());
        restaurant.setActive(request.isActive());
        return restaurantRepository.save(restaurant);
    }
}
