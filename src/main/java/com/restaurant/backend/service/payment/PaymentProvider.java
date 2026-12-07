package com.restaurant.backend.service.payment;

import java.math.BigDecimal;

public interface PaymentProvider {
    String getName();

    ProviderPaymentResult createPayment(
            Long paymentAttemptId,
            Long orderId,
            BigDecimal amount,
            String currency,
            String demoOutcome);
}
