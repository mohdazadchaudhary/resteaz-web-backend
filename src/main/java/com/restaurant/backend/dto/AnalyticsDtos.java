package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Admin analytics payloads. Every figure is computed from persisted records;
 * no sample or hardcoded business numbers.
 */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record OverviewResponse(BigDecimal todayRevenue, long totalOrders,
                                   long completedOrders, long pendingOrders,
                                   BigDecimal averageOrderValue, long activeTables,
                                   long occupiedTables, long availableTables,
                                   long activeDeliveryOrders, long totalCustomers,
                                   BigDecimal monthlyRevenue, BigDecimal monthlyExpenses,
                                   BigDecimal estimatedNetProfit) {
    }

    public record SalesPoint(LocalDate date, BigDecimal revenue, long orders) {
    }

    public record ItemSales(Long menuItemId, String name, long quantity, BigDecimal revenue) {
    }

    public record PaymentBreakdown(String method, long count, BigDecimal amount) {
    }

    public record FulfilmentBreakdown(String fulfilment, long orders, BigDecimal revenue) {
    }

    public record SalesResponse(LocalDate from, LocalDate to, LocalDate previousFrom,
                                LocalDate previousTo, BigDecimal revenue,
                                BigDecimal previousRevenue, BigDecimal revenueChangePercent,
                                long orders, BigDecimal averageOrderValue,
                                List<SalesPoint> series, List<ItemSales> topItems,
                                List<ItemSales> leastItems, List<PaymentBreakdown> payments,
                                List<FulfilmentBreakdown> fulfilment) {
    }

    public record CustomerSummary(String name, String phone, long orders,
                                  BigDecimal totalSpent, LocalDateTime lastOrderAt) {
    }

    public record PaymentSummary(Long id, Long orderId, BigDecimal amount, String currency,
                                 String method, String provider, String status,
                                 String providerPaymentId, LocalDateTime createdAt) {
    }
}
