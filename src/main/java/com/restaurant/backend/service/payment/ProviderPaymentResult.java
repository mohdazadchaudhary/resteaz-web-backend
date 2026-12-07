package com.restaurant.backend.service.payment;

import com.restaurant.backend.entity.PaymentStatus;

public record ProviderPaymentResult(
        String orderId,
        String paymentId,
        String signature,
        PaymentStatus status) {
}
