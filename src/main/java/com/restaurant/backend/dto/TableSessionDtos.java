package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Table session and bill payloads.
 */
public final class TableSessionDtos {

    private TableSessionDtos() {
    }

    public record SessionOrder(Long orderId, String status, String paymentStatus,
                               String paymentMethod, BigDecimal totalAmount,
                               LocalDateTime createdAt) {
    }

    public record SessionResponse(Long id, Long tableId, String tableNumber, Long restaurantId,
                                  String restaurantName, String status, LocalDateTime openedAt,
                                  LocalDateTime closedAt, BigDecimal billTotal,
                                  BigDecimal paidTotal, BigDecimal balanceDue, long orderCount,
                                  long pendingPaymentCount, String settlementMethod,
                                  BigDecimal settledAmount, String settlementReference,
                                  List<SessionOrder> orders) {
    }

    public record SettleRequest(String paymentMethod, String reference) {
    }

    public record SplitSettleRequest(List<Long> orderIds, String paymentMethod, String reference) {
    }

    public record TransferRequest(Long targetTableId) {
    }

    public record PublicSessionResponse(Long sessionId, Long tableId, String tableNumber,
                                        String status, BigDecimal billTotal, long orderCount) {
    }
}
