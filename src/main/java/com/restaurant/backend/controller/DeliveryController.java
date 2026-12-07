package com.restaurant.backend.controller;

import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.dto.DeliveryStatusRequest;
import com.restaurant.backend.service.DeliveryService;
import com.restaurant.backend.service.routing.RouteNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/deliveries")
@CrossOrigin(origins = "*")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    public ResponseEntity<?> createDelivery(@RequestBody DeliveryRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(deliveryService.createDelivery(request));
        } catch (RouteNotFoundException e) {
            return unprocessable(e);
        } catch (IllegalArgumentException e) {
            return badRequest(e);
        } catch (IllegalStateException e) {
            return conflict(e);
        } catch (DataIntegrityViolationException e) {
            return conflict(new IllegalStateException("Order already has a delivery"));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getDelivery(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(deliveryService.getDelivery(id));
        } catch (IllegalArgumentException e) {
            return notFound(e);
        }
    }

    @GetMapping("/order/{orderId}")
    public ResponseEntity<?> getDeliveryByOrder(@PathVariable Long orderId) {
        try {
            return ResponseEntity.ok(deliveryService.getDeliveryByOrder(orderId));
        } catch (IllegalArgumentException e) {
            return notFound(e);
        }
    }

    @GetMapping("/restaurant/{restaurantId}")
    public ResponseEntity<?> getRestaurantDeliveries(@PathVariable Long restaurantId) {
        try {
            return ResponseEntity.ok(deliveryService.getDeliveriesByRestaurant(restaurantId));
        } catch (IllegalArgumentException e) {
            return badRequest(e);
        }
    }

    @GetMapping("/active")
    public ResponseEntity<?> getActiveDeliveries() {
        return ResponseEntity.ok(deliveryService.getActiveDeliveries());
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable Long id,
                                          @RequestBody DeliveryStatusRequest request) {
        try {
            return ResponseEntity.ok(deliveryService.updateStatus(id, request));
        } catch (IllegalArgumentException e) {
            return badRequest(e);
        } catch (IllegalStateException e) {
            return conflict(e);
        }
    }

    @PostMapping("/{id}/recalculate")
    public ResponseEntity<?> recalculateRoute(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(deliveryService.recalculateRoute(id));
        } catch (RouteNotFoundException e) {
            return unprocessable(e);
        } catch (IllegalArgumentException e) {
            return notFound(e);
        } catch (IllegalStateException e) {
            return conflict(e);
        }
    }

    private ResponseEntity<String> badRequest(Exception e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
    }

    private ResponseEntity<String> notFound(Exception e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
    }

    private ResponseEntity<String> conflict(Exception e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
    }

    private ResponseEntity<String> unprocessable(Exception e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(e.getMessage());
    }
}
