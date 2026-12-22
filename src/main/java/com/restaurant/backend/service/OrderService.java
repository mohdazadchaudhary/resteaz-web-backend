package com.restaurant.backend.service;

import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.dto.OrderItemRequest;
import com.restaurant.backend.dto.OrderItemAddOnRequest;
import com.restaurant.backend.dto.OrderItemAddOnResponse;
import com.restaurant.backend.dto.OrderItemResponse;
import com.restaurant.backend.dto.OrderRequest;
import com.restaurant.backend.dto.OrderResponse;
import com.restaurant.backend.dto.PaymentResponse;
import com.restaurant.backend.entity.MenuItem;
import com.restaurant.backend.entity.AddOn;
import com.restaurant.backend.entity.Offer;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.OrderItem;
import com.restaurant.backend.entity.OrderItemAddOn;
import com.restaurant.backend.entity.OrderItemStatus;
import com.restaurant.backend.entity.OrderPriority;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.entity.TableSession;
import com.restaurant.backend.repository.MenuItemRepository;
import com.restaurant.backend.repository.AddOnRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import com.restaurant.backend.service.routing.RoutePoint;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final RestaurantTableRepository tableRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final AddOnRepository addOnRepository;
    private final PaymentService paymentService;
    private final DeliveryPricingService deliveryPricingService;
    private final DeliveryService deliveryService;
    private final TableSessionService tableSessionService;
    private final OrderEventService orderEventService;
    private final OfferService offerService;

    public OrderService(
            OrderRepository orderRepository,
            RestaurantTableRepository tableRepository,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            AddOnRepository addOnRepository,
            PaymentService paymentService,
            DeliveryPricingService deliveryPricingService,
            DeliveryService deliveryService,
            TableSessionService tableSessionService,
            OrderEventService orderEventService,
            OfferService offerService) {
        this.orderRepository = orderRepository;
        this.tableRepository = tableRepository;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.addOnRepository = addOnRepository;
        this.paymentService = paymentService;
        this.deliveryPricingService = deliveryPricingService;
        this.deliveryService = deliveryService;
        this.tableSessionService = tableSessionService;
        this.orderEventService = orderEventService;
        this.offerService = offerService;
    }

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Order request is required");
        }
        if (request.getPaymentMethod() == null) {
            throw new IllegalArgumentException("Payment method is required");
        }
        OrderFulfilment fulfilment = request.getFulfilment() == null
                ? OrderFulfilment.DINE_IN
                : request.getFulfilment();

        String idempotencyKey = request.getIdempotencyKey() == null ? "" : request.getIdempotencyKey().trim();
        if (idempotencyKey.isEmpty() || idempotencyKey.length() > 128) {
            throw new IllegalArgumentException("A valid idempotency key (up to 128 characters) is required");
        }

        RestaurantTable table = null;
        Restaurant restaurant;
        String deliveryAddress = null;
        RoutePoint deliveryDestination = null;
        TableSession tableSession = null;

        if (fulfilment == OrderFulfilment.DINE_IN) {
            String qrToken = request.getQrToken() == null ? "" : request.getQrToken().trim();
            if (qrToken.isEmpty()) {
                throw new IllegalArgumentException("Table QR token is required");
            }
            table = tableRepository.findByQrToken(qrToken)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid QR token"));
            if (!table.isActive()) {
                throw new IllegalArgumentException("Table is not active");
            }
            restaurant = table.getRestaurant();
            if (restaurant == null || !restaurant.isActive()) {
                throw new IllegalArgumentException("Restaurant is not active");
            }
            if (!Objects.equals(request.getTableId(), table.getId())) {
                throw new IllegalArgumentException("Table ID does not match the scanned QR code");
            }
            if (!Objects.equals(request.getRestaurantId(), restaurant.getId())) {
                throw new IllegalArgumentException("Restaurant ID does not match the scanned QR code");
            }
            tableSession = tableSessionService.getOrOpenSession(table);
        } else {
            if (request.getRestaurantId() == null) {
                throw new IllegalArgumentException(
                        "Restaurant ID is required for " + fulfilment + " orders");
            }
            restaurant = restaurantRepository.findById(request.getRestaurantId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Restaurant not found with id: " + request.getRestaurantId()));
            if (!restaurant.isActive()) {
                throw new IllegalArgumentException("Restaurant is not active");
            }
            if (fulfilment == OrderFulfilment.DELIVERY) {
                deliveryAddress = trimToNull(request.getDeliveryAddress());
                if (deliveryAddress == null) {
                    throw new IllegalArgumentException("Delivery address is required");
                }
                if (deliveryAddress.length() > 500) {
                    throw new IllegalArgumentException("Delivery address must be at most 500 characters");
                }
                if (request.getDeliveryLatitude() == null || request.getDeliveryLongitude() == null) {
                    throw new IllegalArgumentException("Delivery latitude and longitude are required");
                }
                deliveryDestination = new RoutePoint(
                        request.getDeliveryLatitude(), request.getDeliveryLongitude());
            }
        }

        Order existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existingOrder != null) {
            if (!sameOrderContext(existingOrder, request, fulfilment, table,
                    deliveryAddress, deliveryDestination)) {
                throw new IllegalStateException("Idempotency key was already used for a different order");
            }
            return mapToResponse(existingOrder);
        }

        // Validate order items
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (OrderItemRequest itemRequest : request.getItems()) {
            if (itemRequest == null || itemRequest.getMenuItemId() == null) {
                throw new IllegalArgumentException("Every order item must include a menu item ID");
            }

            // Validate menu item exists
            MenuItem menuItem = menuItemRepository.findById(itemRequest.getMenuItemId())
                    .orElseThrow(() -> new IllegalArgumentException("Menu item not found with id: " + itemRequest.getMenuItemId()));

            // Validate menu item is available
            if (!menuItem.isAvailable() || menuItem.getCategory() == null || !menuItem.getCategory().isActive()) {
                throw new IllegalArgumentException("Menu item '" + menuItem.getName() + "' is not available");
            }

            // Validate quantity
            if (itemRequest.getQuantity() <= 0) {
                throw new IllegalArgumentException("Quantity must be greater than 0 for menu item: " + menuItem.getName());
            }

            // Create order item with actual price from database
            OrderItem orderItem = new OrderItem();
            orderItem.setMenuItem(menuItem);
            orderItem.setQuantity(itemRequest.getQuantity());
            orderItem.setUnitPrice(menuItem.getPrice()); // Use actual price from DB
            List<OrderItemAddOn> selectedAddOns = new ArrayList<>();
            Map<Long, Boolean> seenAddOns = new HashMap<>();
            if (itemRequest.getAddOns() != null) {
                for (OrderItemAddOnRequest addOnRequest : itemRequest.getAddOns()) {
                    if (addOnRequest == null || addOnRequest.getAddOnId() == null) {
                        throw new IllegalArgumentException("Every selected add-on must include an ID");
                    }
                    if (addOnRequest.getQuantity() <= 0 || addOnRequest.getQuantity() > 20) {
                        throw new IllegalArgumentException("Add-on quantity must be between 1 and 20");
                    }
                    if (seenAddOns.put(addOnRequest.getAddOnId(), true) != null) {
                        throw new IllegalArgumentException("An add-on cannot be selected more than once per menu item");
                    }
                    AddOn addOn = addOnRepository.findById(addOnRequest.getAddOnId())
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Add-on not found: " + addOnRequest.getAddOnId()));
                    if (!addOn.isAvailable()) {
                        throw new IllegalArgumentException("Add-on '" + addOn.getName() + "' is not available");
                    }
                    if (menuItem.getAddOns().stream().noneMatch(associated -> associated.getId().equals(addOn.getId()))) {
                        throw new IllegalArgumentException("Add-on '" + addOn.getName()
                                + "' is not available for menu item '" + menuItem.getName() + "'");
                    }

                    OrderItemAddOn snapshot = new OrderItemAddOn();
                    snapshot.setOrderItem(orderItem);
                    snapshot.setAddOnId(addOn.getId());
                    snapshot.setName(addOn.getName());
                    snapshot.setUnitPrice(addOn.getPrice());
                    snapshot.setQuantity(addOnRequest.getQuantity());
                    snapshot.setSubtotal(addOn.getPrice()
                            .multiply(BigDecimal.valueOf(addOnRequest.getQuantity()))
                            .multiply(BigDecimal.valueOf(itemRequest.getQuantity())));
                    selectedAddOns.add(snapshot);
                }
            }
            orderItem.setAddOns(selectedAddOns);
            orderItem.calculateSubtotal(); // Calculate subtotal

            orderItems.add(orderItem);
            totalAmount = totalAmount.add(orderItem.getSubtotal());
        }

        BigDecimal deliveryFee = BigDecimal.ZERO;
        if (fulfilment == OrderFulfilment.DELIVERY) {
            DeliveryPricingService.PricingQuote quote = deliveryPricingService.quote(
                    restaurant, deliveryDestination, totalAmount);
            deliveryFee = quote.finalFee();
        }

        Offer appliedOffer = null;
        BigDecimal discountAmount = BigDecimal.ZERO;
        String offerCode = trimToNull(request.getOfferCode());
        if (offerCode != null) {
            OfferService.DiscountCalculation calculation = offerService.calculate(
                    offerCode, totalAmount, deliveryFee, fulfilment);
            appliedOffer = calculation.offer();
            discountAmount = calculation.discount();
        }

        // Create order
        Order order = new Order();
        order.setFulfilment(fulfilment);
        order.setRestaurant(restaurant);
        order.setTable(table);
        order.setTableSession(tableSession);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(request.getPaymentMethod());
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setIdempotencyKey(idempotencyKey);
        order.setCustomerName(trimToNull(request.getCustomerName()));
        order.setCustomerPhone(trimToNull(request.getCustomerPhone()));
        if (deliveryDestination != null) {
            order.setDeliveryAddress(deliveryAddress);
            order.setDeliveryLatitude(deliveryDestination.latitude());
            order.setDeliveryLongitude(deliveryDestination.longitude());
        }
        order.setDeliveryFee(fulfilment == OrderFulfilment.DELIVERY ? deliveryFee : null);
        order.setAppliedOffer(appliedOffer);
        order.setDiscountAmount(discountAmount);
        order.setTotalAmount(totalAmount.add(deliveryFee).subtract(discountAmount)
                .max(BigDecimal.ZERO));
        order.setItems(orderItems);

        // Set order reference in order items
        for (OrderItem item : orderItems) {
            item.setOrder(order);
        }

        Order savedOrder = orderRepository.save(order);
        if (request.getPaymentMethod() == PaymentMethod.COUNTER) {
            paymentService.createPayment(savedOrder, PaymentMethod.COUNTER, null);
        }
        if (fulfilment == OrderFulfilment.DELIVERY) {
            deliveryService.createDelivery(new DeliveryRequest(
                    savedOrder.getId(), null, deliveryAddress,
                    deliveryDestination.latitude(), deliveryDestination.longitude(),
                    RoutePreference.FASTEST_TIME, null, null));
        }
        if (appliedOffer != null) {
            offerService.markUsed(appliedOffer);
        }
        orderEventService.orderCreated(savedOrder);
        return mapToResponse(savedOrder);
    }

    @Transactional
    public OrderResponse initiatePayment(Long orderId, String demoOutcome) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + orderId));
        if (order.getPaymentMethod() != PaymentMethod.UPI) {
            throw new IllegalStateException("Only UPI orders can be paid online");
        }
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS) {
            return mapToResponse(order);
        }
        if (demoOutcome != null && !demoOutcome.isBlank() && !paymentService.isMockProvider()) {
            throw new IllegalArgumentException("Demo payment outcomes are only supported by the mock provider");
        }
        paymentService.createPayment(order, PaymentMethod.UPI, demoOutcome);
        Order saved = orderRepository.save(order);
        orderEventService.orderUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional
    public OrderResponse retryPayment(Long orderId, String demoOutcome) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + orderId));
        if (order.getPaymentMethod() != PaymentMethod.UPI) {
            throw new IllegalStateException("Only UPI orders can retry online payment");
        }
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS) {
            return mapToResponse(order);
        }
        if (order.getPaymentStatus() != PaymentStatus.FAILED) {
            throw new IllegalStateException("Only failed UPI payments can be retried");
        }
        if (demoOutcome != null && !demoOutcome.isBlank()
                && !paymentService.isMockProvider()) {
            throw new IllegalArgumentException("Demo payment outcomes are only supported by the mock provider");
        }
        return initiatePayment(orderId, demoOutcome);
    }

    private boolean sameItems(Order order, List<OrderItemRequest> requestedItems) {
        if (requestedItems == null || order.getItems().size() != requestedItems.size()) {
            return false;
        }

        Map<OrderItemKey, Integer> savedItems = new HashMap<>();
        for (OrderItem orderItem : order.getItems()) {
            savedItems.merge(orderItemKey(orderItem.getMenuItem().getId(), orderItem.getQuantity(),
                    orderItem.getAddOns().stream().collect(Collectors.toMap(
                            OrderItemAddOn::getAddOnId, OrderItemAddOn::getQuantity))), 1, Integer::sum);
        }

        Map<OrderItemKey, Integer> requestedOrderItems = new HashMap<>();
        for (OrderItemRequest requestedItem : requestedItems) {
            if (requestedItem == null || requestedItem.getMenuItemId() == null) {
                return false;
            }
            Map<Long, Integer> addOns = new HashMap<>();
            if (requestedItem.getAddOns() != null) {
                for (OrderItemAddOnRequest addOn : requestedItem.getAddOns()) {
                    if (addOn == null || addOn.getAddOnId() == null
                            || addOns.put(addOn.getAddOnId(), addOn.getQuantity()) != null) {
                        return false;
                    }
                }
            }
            requestedOrderItems.merge(orderItemKey(requestedItem.getMenuItemId(), requestedItem.getQuantity(), addOns),
                    1, Integer::sum);
        }
        return savedItems.equals(requestedOrderItems);
    }

    private boolean sameOrderContext(Order existingOrder, OrderRequest request,
                                     OrderFulfilment fulfilment, RestaurantTable table,
                                     String deliveryAddress, RoutePoint deliveryDestination) {
        if (effectiveFulfilment(existingOrder) != fulfilment) {
            return false;
        }
        if (existingOrder.getPaymentMethod() != request.getPaymentMethod()) {
            return false;
        }
        String requestedOffer = request.getOfferCode() == null || request.getOfferCode().isBlank()
                ? null
                : request.getOfferCode().trim().toUpperCase(java.util.Locale.ROOT);
        String existingOffer = existingOrder.getAppliedOffer() == null
                ? null
                : existingOrder.getAppliedOffer().getCode();
        if (!Objects.equals(requestedOffer, existingOffer)) {
            return false;
        }
        if (table == null) {
            if (existingOrder.getTable() != null) {
                return false;
            }
        } else if (existingOrder.getTable() == null
                || !existingOrder.getTable().getId().equals(table.getId())) {
            return false;
        }
        if (fulfilment == OrderFulfilment.DELIVERY) {
            if (!Objects.equals(existingOrder.getDeliveryAddress(), deliveryAddress)) {
                return false;
            }
            if (existingOrder.getDeliveryLatitude() == null
                    || existingOrder.getDeliveryLongitude() == null) {
                return false;
            }
            if (Math.abs(existingOrder.getDeliveryLatitude() - deliveryDestination.latitude()) > 1e-9
                    || Math.abs(existingOrder.getDeliveryLongitude() - deliveryDestination.longitude()) > 1e-9) {
                return false;
            }
        }
        return sameItems(existingOrder, request.getItems());
    }

    private static OrderFulfilment effectiveFulfilment(Order order) {
        return order.getFulfilment() == null ? OrderFulfilment.DINE_IN : order.getFulfilment();
    }

    private OrderItemKey orderItemKey(Long menuItemId, int quantity, Map<Long, Integer> addOns) {
        return new OrderItemKey(menuItemId, quantity, Map.copyOf(addOns));
    }

    private record OrderItemKey(Long menuItemId, int quantity, Map<Long, Integer> addOns) {
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        Order order = orderRepository.findByIdWithItems(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));
        return mapToResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getRestaurantOrders(Long restaurantId) {
        return orderRepository.findByRestaurantIdWithItems(restaurantId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getTableOrders(Long tableId) {
        return orderRepository.findByTableIdWithItems(tableId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, String requestedStatus) {
        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new IllegalArgumentException("Order status is required");
        }
        Order order = orderRepository.findByIdWithItems(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));
        OrderStatus nextStatus;
        try {
            nextStatus = OrderStatus.valueOf(requestedStatus.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported order status: " + requestedStatus);
        }
        if (!isLegalTransition(order.getStatus(), nextStatus)) {
            throw new IllegalStateException(
                    "Order status cannot transition from " + order.getStatus() + " to " + nextStatus);
        }
        order.setStatus(nextStatus);
        if (nextStatus == OrderStatus.READY) {
            order.getItems().forEach(item -> item.setStatus(OrderItemStatus.READY));
        }
        Order saved = orderRepository.save(order);
        orderEventService.orderUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional
    public OrderResponse updateItemStatus(Long orderId, Long itemId, String requestedStatus) {
        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new IllegalArgumentException("Item status is required");
        }
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + orderId));
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Order " + orderId + " is " + order.getStatus() + " and cannot be changed");
        }
        OrderItem item = order.getItems().stream()
                .filter(entry -> entry.getId() != null && entry.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Order item not found: " + itemId));
        OrderItemStatus next;
        try {
            next = OrderItemStatus.valueOf(requestedStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported item status: " + requestedStatus);
        }
        OrderItemStatus current = item.getStatus() == null ? OrderItemStatus.PENDING : item.getStatus();
        if (!current.canTransitionTo(next)) {
            throw new IllegalStateException(
                    "Item status cannot transition from " + current + " to " + next);
        }
        item.setStatus(next);
        boolean allReady = order.getItems().stream().allMatch(entry ->
                (entry.getStatus() == null ? OrderItemStatus.PENDING : entry.getStatus())
                        == OrderItemStatus.READY);
        if (order.getStatus() == OrderStatus.PREPARING && allReady) {
            order.setStatus(OrderStatus.READY);
        }
        Order saved = orderRepository.save(order);
        orderEventService.orderUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional
    public OrderResponse updatePriority(Long id, String requestedPriority) {
        if (requestedPriority == null || requestedPriority.isBlank()) {
            throw new IllegalArgumentException("Priority is required");
        }
        Order order = orderRepository.findByIdWithItems(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));
        try {
            order.setPriority(OrderPriority.valueOf(requestedPriority.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported priority: " + requestedPriority);
        }
        Order saved = orderRepository.save(order);
        orderEventService.orderUpdated(saved);
        return mapToResponse(saved);
    }

    @Transactional
    public OrderResponse cancelOrder(Long id) {
        return updateOrderStatus(id, OrderStatus.CANCELLED.name());
    }

    private boolean isLegalTransition(OrderStatus current, OrderStatus next) {
        return switch (current) {
            case PENDING -> next == OrderStatus.CONFIRMED || next == OrderStatus.CANCELLED;
            case CONFIRMED -> next == OrderStatus.PREPARING || next == OrderStatus.CANCELLED;
            case PREPARING -> next == OrderStatus.READY;
            case READY -> next == OrderStatus.COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private OrderResponse mapToResponse(Order order) {
        OrderResponse response = new OrderResponse();
        response.setId(order.getId());
        response.setRestaurantId(order.getRestaurant().getId());
        if (order.getTable() != null) {
            response.setTableId(order.getTable().getId());
            response.setTableNumber(order.getTable().getTableNumber());
        }
        response.setTableSessionId(
                order.getTableSession() == null ? null : order.getTableSession().getId());
        response.setFulfilment(effectiveFulfilment(order).name());
        response.setPriority(order.getPriority() == null
                ? OrderPriority.NORMAL.name()
                : order.getPriority().name());
        response.setStatus(order.getStatus().name());
        response.setPaymentStatus(order.getPaymentStatus().name());
        response.setPaymentMethod(order.getPaymentMethod().name());
        order.getPayments().stream()
                .max(Comparator.comparing(Payment::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Payment::getId, Comparator.nullsFirst(Comparator.naturalOrder())))
                .ifPresent(payment -> response.setPayment(mapPayment(payment)));
        response.setCustomerName(order.getCustomerName());
        response.setCustomerPhone(order.getCustomerPhone());
        response.setDeliveryAddress(order.getDeliveryAddress());
        response.setDeliveryLatitude(order.getDeliveryLatitude());
        response.setDeliveryLongitude(order.getDeliveryLongitude());
        response.setDeliveryFee(order.getDeliveryFee());
        response.setOfferCode(order.getAppliedOffer() == null ? null : order.getAppliedOffer().getCode());
        response.setOfferName(order.getAppliedOffer() == null ? null : order.getAppliedOffer().getName());
        response.setDiscountAmount(order.getDiscountAmount() == null
                ? BigDecimal.ZERO
                : order.getDiscountAmount());
        response.setTotalAmount(order.getTotalAmount());
        response.setCreatedAt(order.getCreatedAt());
        response.setUpdatedAt(order.getUpdatedAt());

        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(this::mapOrderItemToResponse)
                .collect(Collectors.toList());
        response.setItems(itemResponses);

        return response;
    }

    private PaymentResponse mapPayment(Payment payment) {
        PaymentResponse response = new PaymentResponse();
        response.setId(payment.getId());
        response.setAmount(payment.getAmount());
        response.setCurrency(payment.getCurrency());
        response.setMethod(payment.getMethod().name());
        response.setProvider(payment.getProvider());
        response.setProviderOrderId(payment.getProviderOrderId());
        response.setProviderPaymentId(payment.getProviderPaymentId());
        response.setProviderSignature(payment.getProviderSignature());
        response.setStatus(payment.getStatus().name());
        response.setDemo(payment.getProvider().startsWith("MOCK_"));
        return response;
    }

    private OrderItemResponse mapOrderItemToResponse(OrderItem orderItem) {
        OrderItemResponse response = new OrderItemResponse();
        response.setId(orderItem.getId());
        response.setMenuItemId(orderItem.getMenuItem().getId());
        response.setName(orderItem.getMenuItem().getName());
        response.setQuantity(orderItem.getQuantity());
        response.setUnitPrice(orderItem.getUnitPrice());
        response.setSubtotal(orderItem.getSubtotal());
        response.setStatus(orderItem.getStatus() == null
                ? OrderItemStatus.PENDING.name()
                : orderItem.getStatus().name());
        response.setAddOns(orderItem.getAddOns().stream().map(addOn -> {
            OrderItemAddOnResponse addOnResponse = new OrderItemAddOnResponse();
            addOnResponse.setAddOnId(addOn.getAddOnId());
            addOnResponse.setName(addOn.getName());
            addOnResponse.setQuantity(addOn.getQuantity());
            addOnResponse.setUnitPrice(addOn.getUnitPrice());
            addOnResponse.setSubtotal(addOn.getSubtotal());
            return addOnResponse;
        }).toList());
        return response;
    }
}
