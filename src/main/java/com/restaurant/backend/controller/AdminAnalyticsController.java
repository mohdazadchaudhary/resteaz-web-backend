package com.restaurant.backend.controller;

import com.restaurant.backend.dto.AnalyticsDtos.CustomerSummary;
import com.restaurant.backend.dto.AnalyticsDtos.OverviewResponse;
import com.restaurant.backend.dto.AnalyticsDtos.PaymentSummary;
import com.restaurant.backend.dto.AnalyticsDtos.SalesResponse;
import com.restaurant.backend.service.AdminAnalyticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/analytics")
@CrossOrigin(origins = "*")
public class AdminAnalyticsController {

    private final AdminAnalyticsService analyticsService;

    public AdminAnalyticsController(AdminAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public OverviewResponse getOverview() {
        return analyticsService.getOverview();
    }

    @GetMapping("/sales")
    public SalesResponse getSales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analyticsService.getSales(from, to);
    }

    @GetMapping("/customers")
    public List<CustomerSummary> getCustomers() {
        return analyticsService.getCustomers();
    }

    @GetMapping("/payments")
    public List<PaymentSummary> getPayments() {
        return analyticsService.getPayments();
    }
}
