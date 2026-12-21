package com.restaurant.backend.service;

import com.restaurant.backend.Config.OrderWebSocketHandler;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Restaurant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OrderEventServiceTest {

    @Test
    void broadcastsCreatedEventWithoutCustomerText() {
        OrderWebSocketHandler handler = mock(OrderWebSocketHandler.class);
        OrderEventService service = new OrderEventService(handler);
        Restaurant restaurant = new Restaurant();
        restaurant.setId(7L);
        Order order = new Order();
        order.setId(62L);
        order.setRestaurant(restaurant);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setFulfilment(OrderFulfilment.DELIVERY);

        service.orderCreated(order);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(handler).broadcast(captor.capture());
        String payload = captor.getValue();
        assertTrue(payload.contains("\"type\":\"ORDER_CREATED\""));
        assertTrue(payload.contains("\"orderId\":62"));
        assertTrue(payload.contains("\"restaurantId\":7"));
        assertTrue(payload.contains("\"fulfilment\":\"DELIVERY\""));
        assertTrue(payload.contains("\"status\":\"PENDING\""));
    }
}
