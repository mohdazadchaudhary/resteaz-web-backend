package com.restaurant.backend.service;

import com.restaurant.backend.Config.DeliveryWebSocketHandler;
import com.restaurant.backend.entity.Delivery;
import com.restaurant.backend.entity.DeliveryStatus;
import com.restaurant.backend.entity.Order;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DeliveryEventServiceTest {

    @Test
    void broadcastsToTheOrderOfTheDelivery() {
        DeliveryWebSocketHandler handler = mock(DeliveryWebSocketHandler.class);
        DeliveryEventService service = new DeliveryEventService(handler);
        Order order = new Order();
        order.setId(31L);
        Delivery delivery = new Delivery();
        delivery.setId(6L);
        delivery.setOrder(order);
        delivery.setStatus(DeliveryStatus.EN_ROUTE);

        service.deliveryUpdated(delivery);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(handler).broadcastToOrder(eq(31L), captor.capture());
        String payload = captor.getValue();
        assertTrue(payload.contains("\"type\":\"DELIVERY_UPDATED\""));
        assertTrue(payload.contains("\"deliveryId\":6"));
        assertTrue(payload.contains("\"orderId\":31"));
        assertTrue(payload.contains("\"status\":\"EN_ROUTE\""));
    }
}
