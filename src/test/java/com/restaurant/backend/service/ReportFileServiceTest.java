package com.restaurant.backend.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportFileServiceTest {

    @Test
    void rendersPdfAndExcelFromTheSameTable() {
        ReportService reportService = mock(ReportService.class);
        ReportService.ReportTable table = new ReportService.ReportTable(
                "Inventory valuation",
                "Inventory",
                List.of("item", "stock"),
                List.of(Arrays.asList("Rice", 10)));
        when(reportService.inventoryReport()).thenReturn(table);
        ReportFileService fileService = new ReportFileService(reportService);

        byte[] pdf = fileService.inventoryPdf();
        byte[] excel = fileService.inventoryExcel();

        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
        assertEquals('P', (char) excel[0]);
        assertEquals('K', (char) excel[1]);
    }
}
