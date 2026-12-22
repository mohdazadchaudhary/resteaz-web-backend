package com.restaurant.backend.service;

import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.dto.DeliveryResponse;
import com.restaurant.backend.dto.DeliveryStatusRequest;
import com.restaurant.backend.entity.Delivery;
import com.restaurant.backend.entity.DeliveryStatus;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.repository.DeliveryRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.service.routing.RouteLeg;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RestaurantPickupPointResolver;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeliveryServiceTest {

    private DeliveryRepository deliveryRepository;
    private OrderRepository orderRepository;
    private RestaurantRepository restaurantRepository;
    private RoutingProvider routingProvider;
    private DeliveryService deliveryService;

    private Restaurant restaurant;
    private Order order;

    @BeforeEach
    void setUp() {
        deliveryRepository = mock(DeliveryRepository.class);
        orderRepository = mock(OrderRepository.class);
        restaurantRepository = mock(RestaurantRepository.class);
        routingProvider = mock(RoutingProvider.class);
        deliveryService = new DeliveryService(
                deliveryRepository, orderRepository, restaurantRepository, routingProvider,
                new RestaurantPickupPointResolver(12.9716, 77.5946),
                mock(DeliveryEventService.class));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> {
            Delivery delivery = invocation.getArgument(0);
            if (delivery.getId() == null) {
                delivery.setId(99L);
            }
            return delivery;
        });

        restaurant = new Restaurant();
        restaurant.setId(7L);
        restaurant.setName("Test Restaurant");
        restaurant.setActive(true);

        order = new Order();
        order.setId(10L);
        order.setRestaurant(restaurant);
        order.setStatus(OrderStatus.PENDING);
    }

    @Test
    void createsDeliveryFromOrderAndStoresRouteSnapshot() {
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(deliveryRepository.findByOrderId(10L)).thenReturn(Optional.empty());
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route());

        DeliveryResponse response = deliveryService.createDelivery(new DeliveryRequest(
                10L, null, "42 Main Street", 12.9800, 77.6000,
                RoutePreference.FASTEST_TIME, "Ravi", "9999999999"));

        assertEquals(99L, response.id());
        assertEquals(10L, response.orderId());
        assertEquals(7L, response.restaurantId());
        assertEquals("ASSIGNED", response.status());
        assertEquals("TEST_PROVIDER", response.routingProvider());
        assertEquals(2500.0, response.plannedDistanceMeters(), 0.001);
        assertEquals(300.0, response.estimatedDurationSeconds(), 0.001);
        assertEquals(5.0, response.estimatedMinutes(), 0.001);
        assertEquals(3, response.geometry().size());
        verify(routingProvider).route(
                new RoutePoint(12.9716, 77.5946),
                new RoutePoint(12.9800, 77.6000),
                RoutePreference.FASTEST_TIME);
    }

    @Test
    void usesRestaurantCoordinatesAsOriginWhenConfigured() {
        restaurant.setLatitude(12.9500);
        restaurant.setLongitude(77.5500);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(deliveryRepository.findByOrderId(10L)).thenReturn(Optional.empty());
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.SHORTEST_DISTANCE))).thenReturn(route());

        deliveryService.createDelivery(new DeliveryRequest(
                10L, null, "42 Main Street", 12.9800, 77.6000, null, null, null));

        verify(routingProvider).route(
                new RoutePoint(12.9500, 77.5500),
                new RoutePoint(12.9800, 77.6000),
                RoutePreference.SHORTEST_DISTANCE);
    }

    @Test
    void rejectsASecondDeliveryForTheSameOrder() {
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(deliveryRepository.findByOrderId(10L)).thenReturn(Optional.of(new Delivery()));

        assertThrows(IllegalStateException.class, () -> deliveryService.createDelivery(
                new DeliveryRequest(10L, null, "42 Main Street", 12.9800, 77.6000, null, null, null)));
    }

    @Test
    void rejectsDeliveryForCancelledOrder() {
        order.setStatus(OrderStatus.CANCELLED);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> deliveryService.createDelivery(
                new DeliveryRequest(10L, null, "42 Main Street", 12.9800, 77.6000, null, null, null)));
    }

    @Test
    void rejectsMissingDestinationCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> deliveryService.createDelivery(
                new DeliveryRequest(10L, null, "42 Main Street", null, 77.6000, null, null, null)));
    }

    @Test
    void rejectsIllegalStatusTransition() {
        when(deliveryRepository.findById(1L)).thenReturn(Optional.of(existingDelivery(DeliveryStatus.PENDING)));

        assertThrows(IllegalStateException.class, () -> deliveryService.updateStatus(
                1L, new DeliveryStatusRequest("DELIVERED", null, null)));
    }

    @Test
    void requiresCourierBeforeAssignment() {
        when(deliveryRepository.findById(1L)).thenReturn(Optional.of(existingDelivery(DeliveryStatus.PENDING)));

        assertThrows(IllegalArgumentException.class, () -> deliveryService.updateStatus(
                1L, new DeliveryStatusRequest("ASSIGNED", null, null)));
    }

    @Test
    void dispatchesDeliveryWithCourierDetails() {
        when(deliveryRepository.findById(1L)).thenReturn(Optional.of(existingDelivery(DeliveryStatus.ASSIGNED)));

        DeliveryResponse response = deliveryService.updateStatus(
                1L, new DeliveryStatusRequest("EN_ROUTE", "Ravi", "9999999999"));

        assertEquals("EN_ROUTE", response.status());
        assertEquals("Ravi", response.courierName());
        assertEquals("9999999999", response.courierPhone());
        assertNotNull(response.dispatchedAt());
    }

    private Delivery existingDelivery(DeliveryStatus status) {
        Delivery delivery = new Delivery();
        delivery.setId(1L);
        delivery.setRestaurant(restaurant);
        delivery.setDestinationAddress("42 Main Street");
        delivery.setDestinationLatitude(12.9800);
        delivery.setDestinationLongitude(77.6000);
        delivery.setStatus(status);
        delivery.setRoutePreference(RoutePreference.SHORTEST_DISTANCE);
        delivery.setRoutingProvider("TEST_PROVIDER");
        delivery.setCourierName(status == DeliveryStatus.ASSIGNED ? "Ravi" : null);
        return delivery;
    }

    private RouteResult route() {
        RoutePoint origin = new RoutePoint(12.9716, 77.5946);
        RoutePoint destination = new RoutePoint(12.9800, 77.6000);
        return new RouteResult(
                origin, destination, origin, destination,
                RoutePreference.FASTEST_TIME,
                "TEST_PROVIDER",
                List.of(new RouteLeg(1, "Head N on Test Road", "Test Road",
                        origin, destination, 2500, 300)),
                List.of(origin, new RoutePoint(12.9750, 77.5970), destination),
                2500, 300);
    }
}
