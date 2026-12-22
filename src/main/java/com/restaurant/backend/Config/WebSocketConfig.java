package com.restaurant.backend.Config;

import com.restaurant.backend.service.AuthTokenService;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * Registers the staff order-events WebSocket. The handshake requires a valid
 * bearer token in the `token` query parameter (browsers cannot set headers on
 * WebSocket handshakes).
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final OrderWebSocketHandler orderWebSocketHandler;
    private final DeliveryWebSocketHandler deliveryWebSocketHandler;
    private final AuthTokenService authTokenService;

    public WebSocketConfig(OrderWebSocketHandler orderWebSocketHandler,
                           DeliveryWebSocketHandler deliveryWebSocketHandler,
                           AuthTokenService authTokenService) {
        this.orderWebSocketHandler = orderWebSocketHandler;
        this.deliveryWebSocketHandler = deliveryWebSocketHandler;
        this.authTokenService = authTokenService;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(orderWebSocketHandler, "/ws/orders")
                .addInterceptors(new TokenHandshakeInterceptor(authTokenService))
                .setAllowedOriginPatterns("*");
        registry.addHandler(deliveryWebSocketHandler, "/ws/deliveries")
                .addInterceptors(new OrderIdHandshakeInterceptor())
                .setAllowedOriginPatterns("*");
    }

    /**
     * Customer tracking is keyed by order id, matching the public REST tracking
     * endpoint (which is also unauthenticated by design).
     */
    private static final class OrderIdHandshakeInterceptor implements HandshakeInterceptor {

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Map<String, Object> attributes) {
            if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                return false;
            }
            String orderId = servletRequest.getServletRequest().getParameter("orderId");
            try {
                attributes.put("orderId", Long.parseLong(orderId));
                return true;
            } catch (NumberFormatException exception) {
                return false;
            }
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Exception exception) {
            // no-op
        }
    }

    private static final class TokenHandshakeInterceptor implements HandshakeInterceptor {

        private final AuthTokenService authTokenService;

        private TokenHandshakeInterceptor(AuthTokenService authTokenService) {
            this.authTokenService = authTokenService;
        }

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Map<String, Object> attributes) {
            if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                return false;
            }
            String token = servletRequest.getServletRequest().getParameter("token");
            return authTokenService.authenticate(token).isPresent();
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Exception exception) {
            // no-op
        }
    }
}
