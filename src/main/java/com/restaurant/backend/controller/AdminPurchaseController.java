package com.restaurant.backend.controller;

import com.restaurant.backend.dto.PurchaseDtos.PurchasePaymentRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseResponse;
import com.restaurant.backend.service.PurchaseService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/purchases")
@CrossOrigin(origins = "*")
public class AdminPurchaseController {

    private final PurchaseService purchaseService;

    public AdminPurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public List<PurchaseResponse> getPurchases() {
        return purchaseService.getPurchases();
    }

    @GetMapping("/{id}")
    public PurchaseResponse getPurchase(@PathVariable Long id) {
        return purchaseService.getPurchase(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse createPurchase(@RequestBody PurchaseRequest request) {
        return purchaseService.createPurchase(request);
    }

    @PostMapping("/{id}/payments")
    public PurchaseResponse recordPayment(@PathVariable Long id,
                                          @RequestBody PurchasePaymentRequest request) {
        return purchaseService.recordPayment(id, request);
    }
}
