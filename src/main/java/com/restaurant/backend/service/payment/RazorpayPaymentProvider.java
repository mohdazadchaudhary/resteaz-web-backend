package com.restaurant.backend.service.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "razorpay")
public class RazorpayPaymentProvider implements PaymentProvider {

    private final String keyId;
    private final String keySecret;

    public RazorpayPaymentProvider(
            @Value("${razorpay.key-id:}") String keyId,
            @Value("${razorpay.key-secret:}") String keySecret) {
        this.keyId = keyId;
        this.keySecret = keySecret;
    }

    @Override
    public String getName() {
        return "RAZORPAY";
    }

    @Override
    public ProviderPaymentResult createPayment(
            Long paymentAttemptId,
            Long orderId,
            BigDecimal amount,
            String currency,
            String demoOutcome) {
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new IllegalStateException(
                    "Razorpay is not configured. Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
        }
        throw new UnsupportedOperationException(
                "Razorpay API calls are not implemented yet; the configured provider is a scaffold only.");
    }
}
