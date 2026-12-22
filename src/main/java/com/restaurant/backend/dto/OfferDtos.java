package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Offer management and validation payloads.
 */
public final class OfferDtos {

    private OfferDtos() {
    }

    public record OfferRequest(String code, String name, String description, String type,
                               BigDecimal value, BigDecimal minimumOrderAmount,
                               BigDecimal maximumDiscount, LocalDate validFrom,
                               LocalDate validTo, Integer usageLimit, Boolean active,
                               String applicableFulfilment) {
    }

    public record OfferResponse(Long id, String code, String name, String description,
                                String type, BigDecimal value, BigDecimal minimumOrderAmount,
                                BigDecimal maximumDiscount, LocalDate validFrom,
                                LocalDate validTo, boolean active, Integer usageLimit,
                                int usedCount, String applicableFulfilment,
                                LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record OfferStatusRequest(Boolean active) {
    }

    public record OfferValidationRequest(String code, BigDecimal orderSubtotal,
                                         BigDecimal deliveryFee, String fulfilment) {
    }

    public record OfferValidationResponse(boolean valid, String code, String name, String type,
                                          BigDecimal discountAmount, String message) {
    }
}
