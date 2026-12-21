package com.restaurant.backend.service;

import com.restaurant.backend.Config.OrderWebSocketHandler;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Builds small order-event payloads and broadcasts them to connected staff
 * clients. The payload deliberately contains no free-text customer data.
 */
@Service
public class OrderEventService {

    private final OrderWebSocketHandler webSocketHandler;

    public OrderEventService(OrderWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    public void orderCreated(Order order) {
        publish("ORDER_CREATED", order);
    }

    public void orderUpdated(Order order) {
        publish("ORDER_UPDATED", order);
    }

    private void publish(String type, Order order) {
        if (order == null || order.getId() == null || order.getRestaurant() == null) {
            return;
        }
        OrderFulfilment fulfilment = order.getFulfilment() == null
                ? OrderFulfilment.DINE_IN
                : order.getFulfilment();
        String payload = "{"
                + "\"type\":\"" + type + "\","
                + "\"orderId\":" + order.getId() + ","
                + "\"restaurantId\":" + order.getRestaurant().getId() + ","
                + "\"status\":\"" + order.getStatus() + "\","
                + "\"paymentStatus\":\"" + order.getPaymentStatus() + "\","
                + "\"fulfilment\":\"" + fulfilment + "\","
                + "\"occurredAt\":\"" + LocalDateTime.now() + "\""
                + "}";
        webSocketHandler.broadcast(payload);
    }
}
