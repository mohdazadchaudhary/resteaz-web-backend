package com.restaurant.backend.controller;

import com.restaurant.backend.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Downloadable CSV reports for the admin portal.
 */
@RestController
@RequestMapping("/api/admin/reports")
@CrossOrigin(origins = "*")
public class AdminReportController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv");

    private final ReportService reportService;

    public AdminReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/sales.csv")
    public ResponseEntity<String> salesCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return csv("sales.csv", reportService.salesCsv(from, to));
    }

    @GetMapping("/inventory.csv")
    public ResponseEntity<String> inventoryCsv() {
        return csv("inventory.csv", reportService.inventoryCsv());
    }

    @GetMapping("/payroll.csv")
    public ResponseEntity<String> payrollCsv(@RequestParam(required = false) String month) {
        return csv("payroll.csv", reportService.payrollCsv(month));
    }

    @GetMapping("/attendance.csv")
    public ResponseEntity<String> attendanceCsv(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String month) {
        return csv("attendance.csv", reportService.attendanceCsv(employeeId, month));
    }

    private ResponseEntity<String> csv(String filename, String body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(CSV)
                .body(body);
    }
}
