package com.restaurant.backend.controller;

import com.restaurant.backend.service.ReportFileService;
import com.restaurant.backend.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Downloadable reports: CSV, PDF and Excel for the same underlying tables.
 */
@RestController
@RequestMapping("/api/admin/reports")
@CrossOrigin(origins = "*")
public class AdminReportController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv");
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reportService;
    private final ReportFileService reportFileService;

    public AdminReportController(ReportService reportService,
                                 ReportFileService reportFileService) {
        this.reportService = reportService;
        this.reportFileService = reportFileService;
    }

    // CSV

    @GetMapping("/sales.csv")
    public ResponseEntity<String> salesCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return textFile("sales.csv", reportService.salesCsv(from, to));
    }

    @GetMapping("/inventory.csv")
    public ResponseEntity<String> inventoryCsv() {
        return textFile("inventory.csv", reportService.inventoryCsv());
    }

    @GetMapping("/payroll.csv")
    public ResponseEntity<String> payrollCsv(@RequestParam(required = false) String month) {
        return textFile("payroll.csv", reportService.payrollCsv(month));
    }

    @GetMapping("/attendance.csv")
    public ResponseEntity<String> attendanceCsv(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String month) {
        return textFile("attendance.csv", reportService.attendanceCsv(employeeId, month));
    }

    // PDF

    @GetMapping("/sales.pdf")
    public ResponseEntity<byte[]> salesPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return pdfFile("sales.pdf", reportFileService.salesPdf(from, to));
    }

    @GetMapping("/inventory.pdf")
    public ResponseEntity<byte[]> inventoryPdf() {
        return pdfFile("inventory.pdf", reportFileService.inventoryPdf());
    }

    @GetMapping("/payroll.pdf")
    public ResponseEntity<byte[]> payrollPdf(@RequestParam(required = false) String month) {
        return pdfFile("payroll.pdf", reportFileService.payrollPdf(month));
    }

    @GetMapping("/attendance.pdf")
    public ResponseEntity<byte[]> attendancePdf(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String month) {
        return pdfFile("attendance.pdf", reportFileService.attendancePdf(employeeId, month));
    }

    // Excel

    @GetMapping("/sales.xlsx")
    public ResponseEntity<byte[]> salesExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return excelFile("sales.xlsx", reportFileService.salesExcel(from, to));
    }

    @GetMapping("/inventory.xlsx")
    public ResponseEntity<byte[]> inventoryExcel() {
        return excelFile("inventory.xlsx", reportFileService.inventoryExcel());
    }

    @GetMapping("/payroll.xlsx")
    public ResponseEntity<byte[]> payrollExcel(@RequestParam(required = false) String month) {
        return excelFile("payroll.xlsx", reportFileService.payrollExcel(month));
    }

    @GetMapping("/attendance.xlsx")
    public ResponseEntity<byte[]> attendanceExcel(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String month) {
        return excelFile("attendance.xlsx", reportFileService.attendanceExcel(employeeId, month));
    }

    private ResponseEntity<String> textFile(String filename, String body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(CSV)
                .body(body);
    }

    private ResponseEntity<byte[]> pdfFile(String filename, byte[] body) {
        return binaryFile(filename, MediaType.APPLICATION_PDF, body);
    }

    private ResponseEntity<byte[]> excelFile(String filename, byte[] body) {
        return binaryFile(filename, XLSX, body);
    }

    private ResponseEntity<byte[]> binaryFile(String filename, MediaType type, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(type)
                .body(body);
    }
}
