package com.restaurant.backend.dto;

import com.restaurant.backend.entity.InventoryTransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Request/response payloads for the grocery inventory module.
 */
public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record GroceryItemRequest(String name, String category, String unit,
                                     BigDecimal minimumStock, BigDecimal purchasePrice,
                                     LocalDate expiryDate, String storageLocation,
                                     Long supplierId) {
    }

    public record GroceryItemResponse(Long id, String name, String category, String unit,
                                      BigDecimal stockQuantity, BigDecimal minimumStock,
                                      BigDecimal purchasePrice, BigDecimal stockValue,
                                      LocalDate expiryDate, String storageLocation,
                                      Long supplierId, String supplierName, boolean lowStock,
                                      boolean expiringSoon, boolean active) {
    }

    public record StockAdjustmentRequest(InventoryTransactionType type, BigDecimal quantity,
                                         BigDecimal unitCost, String note) {
    }

    public record InventoryTransactionResponse(Long id, Long itemId, String itemName,
                                               String type, BigDecimal quantity,
                                               BigDecimal unitCost, BigDecimal totalCost,
                                               String note, String createdBy,
                                               LocalDateTime createdAt) {
    }

    public record InventorySummaryResponse(long activeItems, long lowStockItems,
                                           long expiringItems, BigDecimal totalStockValue,
                                           long transactionsToday) {
    }
}
