package com.restaurant.backend.service;

import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.dto.DeliveryResponse;
import com.restaurant.backend.dto.DeliveryStatusRequest;
import com.restaurant.backend.entity.Delivery;
import com.restaurant.backend.entity.DeliveryRoutePoint;
import com.restaurant.backend.entity.DeliveryStatus;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.repository.DeliveryRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.service.routing.RestaurantPickupPointResolver;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Creates and tracks deliveries. Every delivery is planned through the active
 * {@link RoutingProvider} and stores a snapshot of the route (distance, ETA and
 * geometry) so it remains stable while the courier is on the road.
 */
@Service
public class DeliveryService {

    private static final List<DeliveryStatus> ACTIVE_STATUSES = List.of(
            DeliveryStatus.PENDING,
            DeliveryStatus.ASSIGNED,
            DeliveryStatus.EN_ROUTE,
            DeliveryStatus.PICKED_UP);

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final RoutingProvider routingProvider;
    private final RestaurantPickupPointResolver pickupPointResolver;
    private final DeliveryEventService deliveryEventService;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            OrderRepository orderRepository,
            RestaurantRepository restaurantRepository,
            RoutingProvider routingProvider,
            RestaurantPickupPointResolver pickupPointResolver,
            DeliveryEventService deliveryEventService) {
        this.deliveryRepository = deliveryRepository;
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.routingProvider = routingProvider;
        this.pickupPointResolver = pickupPointResolver;
        this.deliveryEventService = deliveryEventService;
    }

    @Transactional
    public DeliveryResponse createDelivery(DeliveryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Delivery request is required");
        }
        String address = trimToNull(request.destinationAddress());
        if (address == null) {
            throw new IllegalArgumentException("Destination address is required");
        }
        if (address.length() > 500) {
            throw new IllegalArgumentException("Destination address must be at most 500 characters");
        }
        RoutePoint destination = request.destination();
        RoutePreference preference = request.preferenceOrDefault();

        Order order = null;
        Restaurant restaurant;
        if (request.orderId() != null) {
            order = orderRepository.findById(request.orderId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Order not found with id: " + request.orderId()));
            if (order.getStatus() == OrderStatus.CANCELLED) {
                throw new IllegalStateException("Cannot create a delivery for a cancelled order");
            }
            if (deliveryRepository.findByOrderId(order.getId()).isPresent()) {
                throw new IllegalStateException("Order " + order.getId() + " already has a delivery");
            }
            restaurant = order.getRestaurant();
            if (request.restaurantId() != null && !request.restaurantId().equals(restaurant.getId())) {
                throw new IllegalArgumentException("Restaurant ID does not match the order");
            }
        } else if (request.restaurantId() != null) {
            restaurant = restaurantRepository.findById(request.restaurantId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Restaurant not found with id: " + request.restaurantId()));
        } else {
            throw new IllegalArgumentException("Either orderId or restaurantId is required");
        }
        if (restaurant == null) {
            throw new IllegalArgumentException("Restaurant is required for a delivery");
        }
        if (!restaurant.isActive()) {
            throw new IllegalArgumentException("Restaurant is not active");
        }

        RouteResult route = routingProvider.route(restaurantPoint(restaurant), destination, preference);

        Delivery delivery = new Delivery();
        delivery.setOrder(order);
        delivery.setRestaurant(restaurant);
        delivery.setDestinationAddress(address);
        delivery.setDestinationLatitude(destination.latitude());
        delivery.setDestinationLongitude(destination.longitude());
        delivery.setRoutePreference(preference);
        String courierName = trimToNull(request.courierName());
        delivery.setCourierName(courierName);
        delivery.setCourierPhone(trimToNull(request.courierPhone()));
        delivery.setStatus(courierName == null ? DeliveryStatus.PENDING : DeliveryStatus.ASSIGNED);
        applyRoute(delivery, route);

        Delivery saved = deliveryRepository.save(delivery);
        deliveryEventService.deliveryUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(Long id) {
        return mapToResponse(findDelivery(id));
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDeliveryByOrder(Long orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("Order ID is required");
        }
        return mapToResponse(deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Delivery not found for order: " + orderId)));
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> getDeliveriesByRestaurant(Long restaurantId) {
        if (restaurantId == null) {
            throw new IllegalArgumentException("Restaurant ID is required");
        }
        return deliveryRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> getActiveDeliveries() {
        return deliveryRepository.findByStatusInOrderByCreatedAtDesc(ACTIVE_STATUSES).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public DeliveryResponse updateStatus(Long id, DeliveryStatusRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Delivery status request is required");
        }
        Delivery delivery = findDelivery(id);
        DeliveryStatus next = parseStatus(request.status());
        if (!delivery.getStatus().canTransitionTo(next)) {
            throw new IllegalStateException(
                    "Delivery status cannot transition from " + delivery.getStatus() + " to " + next);
        }

        String requestedCourier = trimToNull(request.courierName());
        if (requestedCourier != null) {
            delivery.setCourierName(requestedCourier);
        }
        String requestedPhone = trimToNull(request.courierPhone());
        if (requestedPhone != null) {
            delivery.setCourierPhone(requestedPhone);
        }
        if ((next == DeliveryStatus.ASSIGNED || next == DeliveryStatus.EN_ROUTE)
                && delivery.getCourierName() == null) {
            throw new IllegalArgumentException("Courier name is required before a delivery can be assigned");
        }

        delivery.setStatus(next);
        if (next == DeliveryStatus.EN_ROUTE && delivery.getDispatchedAt() == null) {
            delivery.setDispatchedAt(LocalDateTime.now());
        }
        if (next == DeliveryStatus.DELIVERED) {
            delivery.setDeliveredAt(LocalDateTime.now());
        }
        Delivery saved = deliveryRepository.save(delivery);
        deliveryEventService.deliveryUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional
    public DeliveryResponse recalculateRoute(Long id) {
        Delivery delivery = findDelivery(id);
        if (!delivery.getStatus().isActive()) {
            throw new IllegalStateException(
                    "Cannot recalculate a delivery that is " + delivery.getStatus());
        }
        RouteResult route = routingProvider.route(
                restaurantPoint(delivery.getRestaurant()),
                new RoutePoint(delivery.getDestinationLatitude(), delivery.getDestinationLongitude()),
                delivery.getRoutePreference());
        applyRoute(delivery, route);
        Delivery saved = deliveryRepository.save(delivery);
        deliveryEventService.deliveryUpdated(saved);
        return mapToResponse(saved);
    }

    private Delivery findDelivery(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Delivery ID is required");
        }
        return deliveryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Delivery not found with id: " + id));
    }

    private RoutePoint restaurantPoint(Restaurant restaurant) {
        return pickupPointResolver.resolve(restaurant);
    }

    private void applyRoute(Delivery delivery, RouteResult route) {
        delivery.setRoutingProvider(route.provider());
        delivery.setPlannedDistanceMeters(route.distanceMeters());
        delivery.setEstimatedDurationSeconds(route.durationSeconds());
        delivery.getRouteGeometry().clear();
        delivery.getRouteGeometry().addAll(route.geometry().stream()
                .map(point -> new DeliveryRoutePoint(point.latitude(), point.longitude()))
                .toList());
    }

    private DeliveryStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Delivery status is required");
        }
        try {
            return DeliveryStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported delivery status: " + value);
        }
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private DeliveryResponse mapToResponse(Delivery delivery) {
        return new DeliveryResponse(
                delivery.getId(),
                delivery.getOrder() == null ? null : delivery.getOrder().getId(),
                delivery.getRestaurant().getId(),
                delivery.getDestinationAddress(),
                delivery.getDestinationLatitude(),
                delivery.getDestinationLongitude(),
                delivery.getStatus().name(),
                delivery.getRoutePreference().name(),
                delivery.getRoutingProvider(),
                delivery.getPlannedDistanceMeters(),
                delivery.getEstimatedDurationSeconds(),
                delivery.getEstimatedDurationSeconds() / 60.0,
                delivery.getCourierName(),
                delivery.getCourierPhone(),
                delivery.getRouteGeometry().stream()
                        .map(point -> new RoutePoint(point.getLatitude(), point.getLongitude()))
                        .toList(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt(),
                delivery.getDispatchedAt(),
                delivery.getDeliveredAt());
    }
}
