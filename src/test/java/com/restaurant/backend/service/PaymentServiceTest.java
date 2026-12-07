package com.restaurant.backend.service;

import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.repository.PaymentRepository;
import com.restaurant.backend.service.payment.MockRazorpayPaymentProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    @Test
    void persistsCounterPaymentAsPendingWithoutProviderIdentifiers() {
        PaymentRepository repository = mock(PaymentRepository.class);
        when(repository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setId(51L);
            return payment;
        });
        PaymentService service = new PaymentService(repository, new MockRazorpayPaymentProvider("SUCCESS"));
        Order order = order();

        Payment payment = service.createPayment(order, PaymentMethod.COUNTER, null);

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals(PaymentMethod.COUNTER, payment.getMethod());
        assertEquals("COUNTER", payment.getProvider());
        assertNull(payment.getProviderOrderId());
        assertEquals(PaymentStatus.PENDING, order.getPaymentStatus());
    }

    @Test
    void persistsMockUpiSuccessAndFailureWithExplicitDemoProviderValues() {
        PaymentRepository repository = mock(PaymentRepository.class);
        when(repository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            if (payment.getId() == null) {
                payment.setId(52L);
            }
            return payment;
        });
        PaymentService service = new PaymentService(repository, new MockRazorpayPaymentProvider("SUCCESS"));
        Order order = order();

        Payment success = service.createPayment(order, PaymentMethod.UPI, "SUCCESS");
        Payment failure = service.createPayment(order, PaymentMethod.UPI, "FAILED");

        assertEquals(PaymentStatus.SUCCESS, success.getStatus());
        assertEquals(PaymentStatus.FAILED, failure.getStatus());
        assertEquals("MOCK_RAZORPAY", success.getProvider());
        assertEquals("DEMO_RZP_ORDER_10", success.getProviderOrderId());
        assertEquals("DEMO_RZP_PAYMENT_52", success.getProviderPaymentId());
        assertTrue(success.getProviderSignature().startsWith("DEMO_SIGNATURE_"));
        assertEquals(PaymentStatus.FAILED, order.getPaymentStatus());
        verify(repository, times(4)).save(any(Payment.class));
    }

    private Order order() {
        Order order = new Order();
        order.setId(10L);
        order.setTotalAmount(new BigDecimal("25.00"));
        return order;
    }
}
