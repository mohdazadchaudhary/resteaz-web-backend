package com.restaurant.backend.service;

import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.PayrollRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    @Test
    void inventoryCsvEscapesCommasAndQuotes() {
        GroceryItemRepository itemRepository = mock(GroceryItemRepository.class);
        GroceryItem item = new GroceryItem();
        item.setId(1L);
        item.setName("Rice, Premium \"Basmati\"");
        item.setUnit("kg");
        item.setStockQuantity(new BigDecimal("10"));
        item.setMinimumStock(new BigDecimal("2"));
        item.setPurchasePrice(new BigDecimal("55"));
        when(itemRepository.findAll()).thenReturn(List.of(item));
        ReportService reportService = new ReportService(
                mock(OrderRepository.class), itemRepository,
                mock(PayrollRepository.class), mock(AttendanceRepository.class));

        String csv = reportService.inventoryCsv();

        assertTrue(csv.startsWith("itemId,name,category,unit"));
        assertTrue(csv.contains("\"Rice, Premium \"\"Basmati\"\"\""));
        assertTrue(csv.contains("550"));
    }
}
