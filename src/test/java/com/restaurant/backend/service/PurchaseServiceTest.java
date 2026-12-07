package com.restaurant.backend.service;

import com.restaurant.backend.dto.InventoryDtos.StockAdjustmentRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseItemRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchasePaymentRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseResponse;
import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.entity.Purchase;
import com.restaurant.backend.entity.PurchaseStatus;
import com.restaurant.backend.entity.Supplier;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.PurchaseRepository;
import com.restaurant.backend.repository.SupplierRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PurchaseServiceTest {

    private SupplierRepository supplierRepository;
    private PurchaseRepository purchaseRepository;
    private GroceryItemRepository groceryItemRepository;
    private InventoryService inventoryService;
    private PurchaseService purchaseService;

    @BeforeEach
    void setUp() {
        supplierRepository = mock(SupplierRepository.class);
        purchaseRepository = mock(PurchaseRepository.class);
        groceryItemRepository = mock(GroceryItemRepository.class);
        inventoryService = mock(InventoryService.class);
        purchaseService = new PurchaseService(
                supplierRepository, purchaseRepository, groceryItemRepository,
                inventoryService, mock(AuditLogService.class));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(invocation -> {
            Purchase purchase = invocation.getArgument(0);
            if (purchase.getId() == null) purchase.setId(9L);
            return purchase;
        });
    }

    @Test
    void receivingPurchaseAddsStockAndTracksSupplierBalance() {
        Supplier supplier = supplier(new BigDecimal("0"));
        GroceryItem rice = groceryItem();
        when(supplierRepository.findById(5L)).thenReturn(Optional.of(supplier));
        when(groceryItemRepository.findById(1L)).thenReturn(Optional.of(rice));

        PurchaseResponse response = purchaseService.createPurchase(new PurchaseRequest(
                5L, "INV-1", LocalDate.now(), new BigDecimal("50"), null,
                List.of(new PurchaseItemRequest(1L, new BigDecimal("2"), new BigDecimal("100")))));

        assertEquals(0, new BigDecimal("200").compareTo(response.totalAmount()));
        assertEquals(0, new BigDecimal("50").compareTo(response.paidAmount()));
        assertEquals("PARTIALLY_PAID", response.status());
        assertEquals(0, new BigDecimal("150").compareTo(supplier.getOutstandingBalance()));
        verify(inventoryService).adjustStock(eq(1L), any(StockAdjustmentRequest.class));
        verify(supplierRepository).save(supplier);
    }

    @Test
    void paymentReducesSupplierOutstandingBalanceAndMarksPurchasePaid() {
        Supplier supplier = supplier(new BigDecimal("150"));
        Purchase purchase = purchase(supplier);
        when(purchaseRepository.findWithItemsById(9L)).thenReturn(Optional.of(purchase));

        PurchaseResponse response = purchaseService.recordPayment(
                9L, new PurchasePaymentRequest(new BigDecimal("150"), "settled"));

        assertEquals("PAID", response.status());
        assertEquals(0, new BigDecimal("200").compareTo(response.paidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(supplier.getOutstandingBalance()));
    }

    @Test
    void rejectsPaymentAboveOutstandingAmount() {
        Supplier supplier = supplier(new BigDecimal("150"));
        Purchase purchase = purchase(supplier);
        when(purchaseRepository.findWithItemsById(9L)).thenReturn(Optional.of(purchase));

        assertThrows(IllegalArgumentException.class, () -> purchaseService.recordPayment(
                9L, new PurchasePaymentRequest(new BigDecimal("151"), null)));
    }

    private Supplier supplier(BigDecimal outstanding) {
        Supplier supplier = new Supplier();
        supplier.setId(5L);
        supplier.setName("Fresh Farms");
        supplier.setOutstandingBalance(outstanding);
        return supplier;
    }

    private GroceryItem groceryItem() {
        GroceryItem item = new GroceryItem();
        item.setId(1L);
        item.setName("Rice");
        item.setUnit("kg");
        return item;
    }

    private Purchase purchase(Supplier supplier) {
        Purchase purchase = new Purchase();
        purchase.setId(9L);
        purchase.setSupplier(supplier);
        purchase.setPurchaseDate(LocalDate.now());
        purchase.setTotalAmount(new BigDecimal("200"));
        purchase.setPaidAmount(new BigDecimal("50"));
        purchase.setStatus(PurchaseStatus.PARTIALLY_PAID);
        return purchase;
    }
}
