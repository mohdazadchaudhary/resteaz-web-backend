package com.restaurant.backend.service;

import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.repository.PaymentRepository;
import com.restaurant.backend.service.payment.PaymentProvider;
import com.restaurant.backend.service.payment.ProviderPaymentResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentProvider paymentProvider;

    public PaymentService(PaymentRepository paymentRepository, PaymentProvider paymentProvider) {
        this.paymentRepository = paymentRepository;
        this.paymentProvider = paymentProvider;
    }

    @Transactional
    public Payment createPayment(Order order, PaymentMethod method, String demoOutcome) {
        if (method == PaymentMethod.UPI && demoOutcome != null
                && !demoOutcome.isBlank() && !paymentProvider.getName().startsWith("MOCK_")) {
            throw new IllegalArgumentException("Demo payment outcomes are only supported by the mock provider");
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency("INR");
        payment.setMethod(method);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setProvider(method == PaymentMethod.COUNTER ? "COUNTER" : paymentProvider.getName());
        order.addPayment(payment);

        Payment savedPayment = paymentRepository.save(payment);
        if (method == PaymentMethod.UPI) {
            ProviderPaymentResult result = paymentProvider.createPayment(
                    savedPayment.getId(), order.getId(), payment.getAmount(), payment.getCurrency(), demoOutcome);
            savedPayment.setProviderOrderId(result.orderId());
            savedPayment.setProviderPaymentId(result.paymentId());
            savedPayment.setProviderSignature(result.signature());
            savedPayment.setStatus(result.status());
        }
        order.setPaymentStatus(savedPayment.getStatus());
        return paymentRepository.save(savedPayment);
    }

    public boolean isMockProvider() {
        return paymentProvider.getName().startsWith("MOCK_");
    }

    /**
     * Records a successful payment collected at the table during bill
     * settlement and marks the order paid. Returns null when nothing was due.
     */
    @Transactional
    public Payment recordSettlementPayment(Order order, PaymentMethod method, String reference) {
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS) {
            return null;
        }
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency("INR");
        payment.setMethod(method);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setProvider("TABLE_SETTLEMENT");
        payment.setProviderPaymentId(reference);
        order.addPayment(payment);
        order.setPaymentStatus(PaymentStatus.SUCCESS);
        return paymentRepository.save(payment);
    }
}
