package com.restaurant.backend.controller;

import com.restaurant.backend.dto.OrderResponse;
import com.restaurant.backend.dto.PaymentRequest;
import com.restaurant.backend.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@CrossOrigin(origins = "*")
public class PaymentController {

    private final OrderService orderService;

    public PaymentController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders/{orderId}")
    public ResponseEntity<?> initiatePayment(
            @PathVariable Long orderId, @RequestBody(required = false) PaymentRequest request) {
        try {
            return ResponseEntity.ok(orderService.initiatePayment(
                    orderId, request == null ? null : request.getDemoPaymentOutcome()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }
}
