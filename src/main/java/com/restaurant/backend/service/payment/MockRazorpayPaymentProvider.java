package com.restaurant.backend.service.payment;

import com.restaurant.backend.entity.PaymentStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "mock", matchIfMissing = true)
public class MockRazorpayPaymentProvider implements PaymentProvider {

    private final PaymentStatus configuredOutcome;

    public MockRazorpayPaymentProvider(
            @Value("${app.payment.mock.outcome:SUCCESS}") String configuredOutcome) {
        this.configuredOutcome = parseOutcome(configuredOutcome);
    }

    @Override
    public String getName() {
        return "MOCK_RAZORPAY";
    }

    @Override
    public ProviderPaymentResult createPayment(
            Long paymentAttemptId,
            Long orderId,
            BigDecimal amount,
            String currency,
            String demoOutcome) {
        PaymentStatus outcome = demoOutcome == null || demoOutcome.isBlank()
                ? configuredOutcome
                : parseOutcome(demoOutcome);
        return new ProviderPaymentResult(
                "DEMO_RZP_ORDER_" + orderId,
                "DEMO_RZP_PAYMENT_" + paymentAttemptId,
                "DEMO_SIGNATURE_NOT_VALID_FOR_RAZORPAY_" + paymentAttemptId,
                outcome);
    }

    private PaymentStatus parseOutcome(String value) {
        try {
            PaymentStatus status = PaymentStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
            if (status != PaymentStatus.SUCCESS && status != PaymentStatus.FAILED) {
                throw new IllegalArgumentException("Mock payment outcome must be SUCCESS or FAILED");
            }
            return status;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Mock payment outcome must be SUCCESS or FAILED", exception);
        }
    }
}
