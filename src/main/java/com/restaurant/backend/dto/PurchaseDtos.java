package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Request/response payloads for suppliers and purchases.
 */
public final class PurchaseDtos {

    private PurchaseDtos() {
    }

    public record SupplierRequest(String name, String contactName, String phone,
                                  String email, String address) {
    }

    public record PurchaseItemRequest(Long groceryItemId, BigDecimal quantity,
                                      BigDecimal unitCost) {
    }

    public record PurchaseRequest(Long supplierId, String invoiceNumber,
                                  LocalDate purchaseDate, BigDecimal paidAmount,
                                  String notes, List<PurchaseItemRequest> items) {
    }

    public record PurchasePaymentRequest(BigDecimal amount, String note) {
    }

    public record PurchaseItemResponse(Long groceryItemId, String itemName,
                                       BigDecimal quantity, BigDecimal unitCost,
                                       BigDecimal subtotal) {
    }

    public record PurchaseResponse(Long id, Long supplierId, String supplierName,
                                   String invoiceNumber, LocalDate purchaseDate,
                                   BigDecimal totalAmount, BigDecimal paidAmount,
                                   String status, String notes, LocalDateTime createdAt,
                                   List<PurchaseItemResponse> items) {
    }
}
