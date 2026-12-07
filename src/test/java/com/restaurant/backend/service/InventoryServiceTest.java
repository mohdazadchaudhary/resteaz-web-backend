package com.restaurant.backend.service;

import com.restaurant.backend.dto.InventoryDtos.InventorySummaryResponse;
import com.restaurant.backend.dto.InventoryDtos.StockAdjustmentRequest;
import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.entity.InventoryTransaction;
import com.restaurant.backend.entity.InventoryTransactionType;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.InventoryTransactionRepository;
import com.restaurant.backend.repository.SupplierRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceTest {

    private GroceryItemRepository itemRepository;
    private InventoryTransactionRepository transactionRepository;
    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        itemRepository = mock(GroceryItemRepository.class);
        transactionRepository = mock(InventoryTransactionRepository.class);
        inventoryService = new InventoryService(
                itemRepository,
                transactionRepository,
                mock(SupplierRepository.class),
                mock(AuditLogService.class));
        when(itemRepository.save(any(GroceryItem.class))).thenAnswer(invocation -> {
            GroceryItem item = invocation.getArgument(0);
            if (item.getId() == null) item.setId(1L);
            return item;
        });
    }

    @Test
    void consumptionReducesStockAndWritesSignedLedgerEntry() {
        GroceryItem rice = item("Rice", "10.000", "4.000");
        when(itemRepository.findById(1L)).thenReturn(Optional.of(rice));

        inventoryService.adjustStock(1L, new StockAdjustmentRequest(
                InventoryTransactionType.CONSUMPTION, new BigDecimal("3"), null, "Dinner prep"));

        assertEquals(0, new BigDecimal("7.000").compareTo(rice.getStockQuantity()));
        ArgumentCaptor<InventoryTransaction> captor = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertEquals(0, new BigDecimal("-3").compareTo(captor.getValue().getQuantity()));
        assertEquals(InventoryTransactionType.CONSUMPTION, captor.getValue().getType());
    }

    @Test
    void rejectsStockDeductionBelowZero() {
        GroceryItem rice = item("Rice", "2.000", "4.000");
        when(itemRepository.findById(1L)).thenReturn(Optional.of(rice));

        assertThrows(IllegalStateException.class, () -> inventoryService.adjustStock(
                1L, new StockAdjustmentRequest(
                        InventoryTransactionType.WASTAGE, new BigDecimal("5"), null, null)));
        verify(transactionRepository, never()).save(any(InventoryTransaction.class));
    }

    @Test
    void purchaseUpdatesCostAndAddsStock() {
        GroceryItem rice = item("Rice", "1.000", "0.000");
        when(itemRepository.findById(1L)).thenReturn(Optional.of(rice));

        inventoryService.adjustStock(1L, new StockAdjustmentRequest(
                InventoryTransactionType.PURCHASE, new BigDecimal("10"), new BigDecimal("55"), "INV-1"));

        assertEquals(0, new BigDecimal("11.000").compareTo(rice.getStockQuantity()));
        assertEquals(0, new BigDecimal("55").compareTo(rice.getPurchasePrice()));
    }

    @Test
    void summaryAggregatesValueAndAlerts() {
        GroceryItem low = item("Rice", "1.000", "5.000");
        low.setPurchasePrice(new BigDecimal("40"));
        GroceryItem healthy = item("Oil", "10.000", "2.000");
        healthy.setPurchasePrice(new BigDecimal("120"));
        when(itemRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(low, healthy));
        when(transactionRepository.countByCreatedAtBetween(any(), any())).thenReturn(2L);

        InventorySummaryResponse summary = inventoryService.getSummary();

        assertEquals(2, summary.activeItems());
        assertEquals(1, summary.lowStockItems());
        assertEquals(0, summary.expiringItems());
        assertEquals(0, new BigDecimal("1240.00").compareTo(summary.totalStockValue()));
        assertEquals(2, summary.transactionsToday());
        assertTrue(low.isLowStock());
    }

    private GroceryItem item(String name, String stock, String minimum) {
        GroceryItem item = new GroceryItem();
        item.setId(1L);
        item.setName(name);
        item.setUnit("kg");
        item.setStockQuantity(new BigDecimal(stock));
        item.setMinimumStock(new BigDecimal(minimum));
        return item;
    }
}
