package com.restaurant.backend.controller;

import com.restaurant.backend.dto.InventoryDtos.GroceryItemRequest;
import com.restaurant.backend.dto.InventoryDtos.GroceryItemResponse;
import com.restaurant.backend.dto.InventoryDtos.InventorySummaryResponse;
import com.restaurant.backend.dto.InventoryDtos.InventoryTransactionResponse;
import com.restaurant.backend.dto.InventoryDtos.StockAdjustmentRequest;
import com.restaurant.backend.service.InventoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/inventory")
@CrossOrigin(origins = "*")
public class AdminInventoryController {

    private final InventoryService inventoryService;

    public AdminInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public List<GroceryItemResponse> getItems() {
        return inventoryService.getItems();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroceryItemResponse createItem(@RequestBody GroceryItemRequest request) {
        return inventoryService.createItem(request);
    }

    @PutMapping("/{id}")
    public GroceryItemResponse updateItem(@PathVariable Long id,
                                          @RequestBody GroceryItemRequest request) {
        return inventoryService.updateItem(id, request);
    }

    @DeleteMapping("/{id}")
    public GroceryItemResponse deactivateItem(@PathVariable Long id) {
        return inventoryService.deactivateItem(id);
    }

    @PostMapping("/{id}/transactions")
    public GroceryItemResponse adjustStock(@PathVariable Long id,
                                           @RequestBody StockAdjustmentRequest request) {
        return inventoryService.adjustStock(id, request);
    }

    @GetMapping("/transactions")
    public List<InventoryTransactionResponse> getTransactions(
            @RequestParam(required = false) Long itemId) {
        return inventoryService.getTransactions(itemId);
    }

    @GetMapping("/summary")
    public InventorySummaryResponse getSummary() {
        return inventoryService.getSummary();
    }
}
