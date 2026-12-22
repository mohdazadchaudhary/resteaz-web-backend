package com.restaurant.backend.Config;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Customer delivery-tracking socket. Each connection subscribes to one order
 * id (set during the handshake) and receives only that order's delivery events.
 */
@Component
public class DeliveryWebSocketHandler extends TextWebSocketHandler {

    private final Map<WebSocketSession, Long> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Object orderId = session.getAttributes().get("orderId");
        if (orderId instanceof Long id) {
            sessions.put(session, id);
        } else {
            session.close(CloseStatus.BAD_DATA.withReason("orderId is required"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        sessions.remove(session);
        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    public void broadcastToOrder(Long orderId, String message) {
        TextMessage textMessage = new TextMessage(message);
        sessions.forEach((session, subscribedOrderId) -> {
            if (!subscribedOrderId.equals(orderId)) {
                return;
            }
            if (!session.isOpen()) {
                sessions.remove(session);
                return;
            }
            try {
                synchronized (session) {
                    session.sendMessage(textMessage);
                }
            } catch (IOException exception) {
                sessions.remove(session);
            }
        });
    }

    public int connectedSessions() {
        return sessions.size();
    }
}
