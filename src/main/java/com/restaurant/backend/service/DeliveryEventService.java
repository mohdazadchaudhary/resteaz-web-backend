package com.restaurant.backend.service;

import com.restaurant.backend.Config.DeliveryWebSocketHandler;
import com.restaurant.backend.entity.Delivery;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Broadcasts delivery status changes to the customer tracking page for the
 * delivery's order.
 */
@Service
public class DeliveryEventService {

    private final DeliveryWebSocketHandler webSocketHandler;

    public DeliveryEventService(DeliveryWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    public void deliveryUpdated(Delivery delivery) {
        if (delivery == null || delivery.getId() == null || delivery.getOrder() == null) {
            return;
        }
        Long orderId = delivery.getOrder().getId();
        String payload = "{"
                + "\"type\":\"DELIVERY_UPDATED\","
                + "\"deliveryId\":" + delivery.getId() + ","
                + "\"orderId\":" + orderId + ","
                + "\"status\":\"" + delivery.getStatus() + "\","
                + "\"occurredAt\":\"" + LocalDateTime.now() + "\""
                + "}";
        webSocketHandler.broadcastToOrder(orderId, payload);
    }
}
