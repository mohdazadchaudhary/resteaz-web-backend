package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RestaurantTable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class OrderKdsPaymentFlowTest {

    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private RestaurantRepository restaurantRepository;
    @Autowired
    private RestaurantTableRepository tableRepository;
    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    void persistsPaymentStatusesAndOnlyQueuesCounterOrSuccessfulUpiOrders() {
        Restaurant restaurant = new Restaurant();
        restaurant.setName("Payment flow test " + UUID.randomUUID());
        restaurant = restaurantRepository.saveAndFlush(restaurant);

        RestaurantTable table = new RestaurantTable();
        table.setRestaurant(restaurant);
        table.setTableNumber("T-" + UUID.randomUUID());
        table.setQrToken(UUID.randomUUID().toString());
        table = tableRepository.saveAndFlush(table);

        Order counterOrder = createOrder(restaurant, table, PaymentMethod.COUNTER, PaymentStatus.PENDING);
        Order failedUpiOrder = createOrder(restaurant, table, PaymentMethod.UPI, PaymentStatus.FAILED);
        Order successfulUpiOrder = createOrder(restaurant, table, PaymentMethod.UPI, PaymentStatus.SUCCESS);

        Payment counterPayment = persistPayment(counterOrder, PaymentMethod.COUNTER, "COUNTER", PaymentStatus.PENDING);
        Payment failedPayment = persistPayment(
                failedUpiOrder, PaymentMethod.UPI, "MOCK_RAZORPAY", PaymentStatus.FAILED);
        Payment successfulPayment = persistPayment(
                successfulUpiOrder, PaymentMethod.UPI, "MOCK_RAZORPAY", PaymentStatus.SUCCESS);

        List<Order> kitchenOrders = orderRepository.findByRestaurantIdWithItems(restaurant.getId());
        List<Long> kitchenOrderIds = kitchenOrders.stream().map(Order::getId).toList();

        assertEquals(2, kitchenOrders.size());
        assertTrue(kitchenOrderIds.contains(counterOrder.getId()));
        assertTrue(kitchenOrderIds.contains(successfulUpiOrder.getId()));
        assertFalse(kitchenOrderIds.contains(failedUpiOrder.getId()));
        assertEquals(PaymentStatus.PENDING, paymentRepository.findById(counterPayment.getId()).orElseThrow().getStatus());
        assertEquals(PaymentStatus.FAILED, paymentRepository.findById(failedPayment.getId()).orElseThrow().getStatus());
        assertEquals(PaymentStatus.SUCCESS,
                paymentRepository.findById(successfulPayment.getId()).orElseThrow().getStatus());
    }

    private Order createOrder(
            Restaurant restaurant, RestaurantTable table, PaymentMethod method, PaymentStatus status) {
        Order order = new Order();
        order.setRestaurant(restaurant);
        order.setTable(table);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(method);
        order.setPaymentStatus(status);
        order.setIdempotencyKey(UUID.randomUUID().toString());
        order.setTotalAmount(new BigDecimal("25.00"));
        return orderRepository.saveAndFlush(order);
    }

    private Payment persistPayment(Order order, PaymentMethod method, String provider, PaymentStatus status) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency("INR");
        payment.setMethod(method);
        payment.setProvider(provider);
        payment.setStatus(status);
        return paymentRepository.saveAndFlush(payment);
    }
}
