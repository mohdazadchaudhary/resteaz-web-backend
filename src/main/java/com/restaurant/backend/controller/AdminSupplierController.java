package com.restaurant.backend.controller;

import com.restaurant.backend.dto.PurchaseDtos.SupplierRequest;
import com.restaurant.backend.entity.Supplier;
import com.restaurant.backend.service.PurchaseService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/suppliers")
@CrossOrigin(origins = "*")
public class AdminSupplierController {

    private final PurchaseService purchaseService;

    public AdminSupplierController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public List<Supplier> getSuppliers() {
        return purchaseService.getSuppliers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Supplier createSupplier(@RequestBody SupplierRequest request) {
        return purchaseService.createSupplier(request);
    }

    @PutMapping("/{id}")
    public Supplier updateSupplier(@PathVariable Long id,
                                   @RequestBody SupplierRequest request) {
        return purchaseService.updateSupplier(id, request);
    }
}
