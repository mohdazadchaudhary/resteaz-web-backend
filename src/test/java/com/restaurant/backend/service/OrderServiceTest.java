package com.restaurant.backend.service;

import com.restaurant.backend.dto.OrderItemRequest;
import com.restaurant.backend.dto.OrderItemAddOnRequest;
import com.restaurant.backend.dto.OrderRequest;
import com.restaurant.backend.dto.OrderResponse;
import com.restaurant.backend.dto.TableResponse;
import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.entity.MenuItem;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.OrderItem;
import com.restaurant.backend.entity.AddOn;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.repository.MenuItemRepository;
import com.restaurant.backend.repository.AddOnRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.PaymentRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.restaurant.backend.service.payment.MockRazorpayPaymentProvider;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private RestaurantTableRepository tableRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private MenuItemRepository menuItemRepository;
    @Mock
    private AddOnRepository addOnRepository;
    @Mock
    private PaymentService paymentService;
    @Mock
    private DeliveryPricingService deliveryPricingService;
    @Mock
    private DeliveryService deliveryService;
    @Mock
    private TableSessionService tableSessionService;
    @Mock
    private OrderEventService orderEventService;
    @Mock
    private OfferService offerService;

    private OrderService orderService;
    private TableService tableService;
    private RestaurantTable table;
    private MenuItem menuItem;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                orderRepository, tableRepository, restaurantRepository, menuItemRepository,
                addOnRepository, paymentService, deliveryPricingService, deliveryService,
                tableSessionService, orderEventService, offerService);
        tableService = new TableService(tableRepository, restaurantRepository);

        Restaurant restaurant = new Restaurant();
        restaurant.setId(7L);
        restaurant.setName("Test restaurant");

        table = new RestaurantTable();
        table.setId(12L);
        table.setTableNumber("12");
        table.setQrToken("table-qr-token");
        table.setRestaurant(restaurant);

        Category category = new Category();
        category.setId(3L);
        category.setName("Mains");

        menuItem = new MenuItem();
        menuItem.setId(21L);
        menuItem.setName("Noodles");
        menuItem.setPrice(new BigDecimal("12.50"));
        menuItem.setCategory(category);
    }

    @Test
    void createsOrderFromScannedQrAndReturnsServerPricedConfirmation() {
        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-1")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(99L);
            return order;
        });

        TableResponse scannedTable = tableService.getTableByQrToken("table-qr-token");
        OrderResponse response = orderService.createOrder(request("table-qr-token", "checkout-1", 2));

        assertEquals(12L, scannedTable.getId());
        assertEquals(7L, scannedTable.getRestaurant().getId());
        assertEquals(99L, response.getId());
        assertEquals(7L, response.getRestaurantId());
        assertEquals(12L, response.getTableId());
        assertEquals("12", response.getTableNumber());
        assertEquals("PENDING", response.getStatus());
        assertEquals("COUNTER", response.getPaymentMethod());
        assertEquals("PENDING", response.getPaymentStatus());
        assertEquals(new BigDecimal("25.00"), response.getTotalAmount());
        assertEquals(2, response.getItems().get(0).getQuantity());
        assertEquals(new BigDecimal("12.50"), response.getItems().get(0).getUnitPrice());
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void failedUpiPaymentCanBeRetriedOnTheSameOrderAndOnlySuccessAdvancesPayment() {
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        AtomicLong paymentIds = new AtomicLong(200);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            if (payment.getId() == null) {
                payment.setId(paymentIds.incrementAndGet());
            }
            return payment;
        });
        PaymentService realPaymentService = new PaymentService(
                paymentRepository, new MockRazorpayPaymentProvider("SUCCESS"));
        orderService = new OrderService(
                orderRepository, tableRepository, restaurantRepository, menuItemRepository,
                addOnRepository, realPaymentService, deliveryPricingService, deliveryService,
                tableSessionService, orderEventService, offerService);
        AtomicReference<Order> storedOrder = new AtomicReference<>();

        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-upi")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(99L);
            storedOrder.set(order);
            return order;
        });
        when(orderRepository.findByIdWithItems(99L)).thenAnswer(invocation -> Optional.of(storedOrder.get()));

        OrderRequest request = request("table-qr-token", "checkout-upi", 2);
        request.setPaymentMethod(PaymentMethod.UPI);
        OrderResponse createdResponse = orderService.createOrder(request);
        OrderResponse failedResponse = orderService.initiatePayment(99L, "FAILED");
        OrderResponse retryResponse = orderService.retryPayment(99L, "SUCCESS");

        assertEquals("PENDING", createdResponse.getPaymentStatus());
        assertNull(createdResponse.getPayment());
        assertEquals(99L, failedResponse.getId());
        assertEquals("FAILED", failedResponse.getPaymentStatus());
        assertEquals("MOCK_RAZORPAY", failedResponse.getPayment().getProvider());
        assertEquals("DEMO_RZP_ORDER_99", failedResponse.getPayment().getProviderOrderId());
        assertEquals("SUCCESS", retryResponse.getPaymentStatus());
        assertEquals("SUCCESS", retryResponse.getPayment().getStatus());
        assertEquals(2, storedOrder.get().getPayments().size());
        verify(paymentRepository, times(4)).save(any(Payment.class));
    }

    @Test
    void duplicateCheckoutKeyReturnsExistingOrderInsteadOfCreatingAnother() {
        Order existingOrder = savedOrder();
        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-1"))
                .thenReturn(Optional.empty(), Optional.of(existingOrder));
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(99L);
            return order;
        });

        OrderResponse firstResponse = orderService.createOrder(request("table-qr-token", "checkout-1", 2));
        OrderResponse retryResponse = orderService.createOrder(request("table-qr-token", "checkout-1", 2));

        assertEquals(firstResponse.getId(), retryResponse.getId());
        verify(orderRepository, times(1)).save(any(Order.class));
    }

    @Test
    void rejectsMismatchedTableAndUnavailableItemsWithoutCreatingOrder() {
        OrderRequest request = request("table-qr-token", "checkout-1", 1);
        request.setTableId(13L);
        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(request));
        verify(orderRepository, never()).save(any(Order.class));

        request.setTableId(12L);
        when(orderRepository.findByIdempotencyKey("checkout-1")).thenReturn(Optional.empty());
        menuItem.setAvailable(false);
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(request));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void pricesAssociatedAddOnsFromDatabaseAndSnapshotsThemOnOrder() {
        AddOn cheese = new AddOn();
        cheese.setId(31L);
        cheese.setName("Extra Cheese");
        cheese.setPrice(new BigDecimal("30.00"));
        cheese.setAvailable(true);
        menuItem.setAddOns(List.of(cheese));

        OrderItemAddOnRequest selected = new OrderItemAddOnRequest();
        selected.setAddOnId(31L);
        selected.setQuantity(1);
        OrderRequest orderRequest = request("table-qr-token", "checkout-add-on", 2);
        orderRequest.getItems().get(0).setAddOns(List.of(selected));

        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-add-on")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(addOnRepository.findById(31L)).thenReturn(Optional.of(cheese));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(101L);
            return order;
        });

        OrderResponse response = orderService.createOrder(orderRequest);

        assertEquals(new BigDecimal("85.00"), response.getTotalAmount());
        assertEquals(new BigDecimal("60.00"), response.getItems().get(0).getAddOns().get(0).getSubtotal());
        assertEquals("Extra Cheese", response.getItems().get(0).getAddOns().get(0).getName());
        assertEquals(new BigDecimal("30.00"), response.getItems().get(0).getAddOns().get(0).getUnitPrice());
    }

    @Test
    void rejectsAddOnsThatAreUnavailableOrNotAttachedToMenuItem() {
        AddOn addOn = new AddOn();
        addOn.setId(32L);
        addOn.setName("Unlinked Extra");
        addOn.setPrice(new BigDecimal("10.00"));
        addOn.setAvailable(true);
        OrderItemAddOnRequest selected = new OrderItemAddOnRequest();
        selected.setAddOnId(32L);
        OrderRequest orderRequest = request("table-qr-token", "checkout-unlinked", 1);
        orderRequest.getItems().get(0).setAddOns(List.of(selected));

        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-unlinked")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(addOnRepository.findById(32L)).thenReturn(Optional.of(addOn));

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(orderRequest));

        addOn.setAvailable(false);
        menuItem.setAddOns(List.of(addOn));
        when(orderRepository.findByIdempotencyKey("checkout-unavailable")).thenReturn(Optional.empty());
        orderRequest.setIdempotencyKey("checkout-unavailable");
        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(orderRequest));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void rejectsInvalidQrAndEmptyCart() {
        when(tableRepository.findByQrToken("invalid")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> tableService.getTableByQrToken("invalid"));
        assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(request("invalid", "checkout-1", 1)));

        OrderRequest emptyCart = request("table-qr-token", "checkout-2", 0);
        emptyCart.setItems(List.of());
        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(emptyCart));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void allowsOnlyLegalForwardTransitionsAndCancellationBeforePreparation() {
        Order order = savedOrder();
        when(orderRepository.findByIdWithItems(99L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals("CONFIRMED", orderService.updateOrderStatus(99L, "CONFIRMED").getStatus());
        assertEquals("PREPARING", orderService.updateOrderStatus(99L, "PREPARING").getStatus());
        assertEquals("READY", orderService.updateOrderStatus(99L, "READY").getStatus());
        assertEquals("COMPLETED", orderService.updateOrderStatus(99L, "COMPLETED").getStatus());
        assertThrows(IllegalStateException.class,
                () -> orderService.updateOrderStatus(99L, "CANCELLED"));

        Order cancellableOrder = savedOrder();
        when(orderRepository.findByIdWithItems(100L)).thenReturn(Optional.of(cancellableOrder));
        assertEquals("CANCELLED", orderService.cancelOrder(100L).getStatus());
        assertThrows(IllegalStateException.class, () -> {
            cancellableOrder.setStatus(OrderStatus.COMPLETED);
            orderService.cancelOrder(100L);
        });
    }

    @Test
    void rejectsSkippingOrderLifecycleStages() {
        Order order = savedOrder();
        when(orderRepository.findByIdWithItems(99L)).thenReturn(Optional.of(order));
        assertThrows(IllegalStateException.class,
                () -> orderService.updateOrderStatus(99L, "PREPARING"));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void createsDeliveryOrderWithPricedFeeAndScheduledDelivery() {
        when(restaurantRepository.findById(7L)).thenReturn(Optional.of(table.getRestaurant()));
        when(orderRepository.findByIdempotencyKey("checkout-delivery")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(deliveryPricingService.quote(any(), any(), any())).thenReturn(quote("35.00"));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(102L);
            return order;
        });

        OrderRequest request = request(null, "checkout-delivery", 2);
        request.setTableId(null);
        request.setFulfilment(OrderFulfilment.DELIVERY);
        request.setDeliveryAddress("42 Main Street");
        request.setDeliveryLatitude(12.9800);
        request.setDeliveryLongitude(77.6000);

        OrderResponse response = orderService.createOrder(request);

        assertEquals("DELIVERY", response.getFulfilment());
        assertEquals("42 Main Street", response.getDeliveryAddress());
        assertEquals(new BigDecimal("35.00"), response.getDeliveryFee());
        assertEquals(new BigDecimal("60.00"), response.getTotalAmount());
        assertNull(response.getTableId());
        assertNull(response.getTableNumber());
        verify(deliveryService).createDelivery(any(DeliveryRequest.class));
    }

    @Test
    void createsPickupOrderWithoutTableOrDeliveryFee() {
        when(restaurantRepository.findById(7L)).thenReturn(Optional.of(table.getRestaurant()));
        when(orderRepository.findByIdempotencyKey("checkout-pickup")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(103L);
            return order;
        });

        OrderRequest request = request(null, "checkout-pickup", 1);
        request.setTableId(null);
        request.setFulfilment(OrderFulfilment.PICKUP);

        OrderResponse response = orderService.createOrder(request);

        assertEquals("PICKUP", response.getFulfilment());
        assertNull(response.getTableId());
        assertNull(response.getDeliveryFee());
        assertEquals(new BigDecimal("12.50"), response.getTotalAmount());
        verify(deliveryService, never()).createDelivery(any());
    }

    @Test
    void rejectsDeliveryWithoutAddressOrCoordinates() {
        when(restaurantRepository.findById(7L)).thenReturn(Optional.of(table.getRestaurant()));
        OrderRequest request = request(null, "checkout-delivery-invalid", 1);
        request.setFulfilment(OrderFulfilment.DELIVERY);
        request.setDeliveryLatitude(12.9800);
        request.setDeliveryLongitude(77.6000);

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(request));

        request.setDeliveryAddress("42 Main Street");
        request.setDeliveryLatitude(null);
        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(request));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void marksItemsIndividuallyAndAutoReadiesTheOrderWhenAllAreReady() {
        Order order = savedOrder();
        order.setStatus(OrderStatus.PREPARING);
        OrderItem first = order.getItems().get(0);
        first.setId(201L);
        OrderItem second = new OrderItem();
        second.setId(202L);
        second.setMenuItem(menuItem);
        second.setQuantity(1);
        second.setUnitPrice(new BigDecimal("12.50"));
        second.setSubtotal(new BigDecimal("12.50"));
        second.setOrder(order);
        order.setItems(List.of(first, second));
        when(orderRepository.findByIdWithItems(99L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse afterStart = orderService.updateItemStatus(99L, 201L, "PREPARING");
        assertEquals("PREPARING", afterStart.getStatus());
        assertEquals("PREPARING", afterStart.getItems().get(0).getStatus());

        orderService.updateItemStatus(99L, 201L, "READY");
        OrderResponse afterAllReady = orderService.updateItemStatus(99L, 202L, "READY");
        assertEquals("READY", afterAllReady.getStatus());
    }

    @Test
    void rejectsBackwardItemTransition() {
        Order order = savedOrder();
        order.getItems().get(0).setId(201L);
        order.getItems().get(0).setStatus(com.restaurant.backend.entity.OrderItemStatus.READY);
        when(orderRepository.findByIdWithItems(99L)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class,
                () -> orderService.updateItemStatus(99L, 201L, "PREPARING"));
    }

    @Test
    void updatesOrderPriority() {
        Order order = savedOrder();
        when(orderRepository.findByIdWithItems(99L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse response = orderService.updatePriority(99L, "urgent");

        assertEquals("URGENT", response.getPriority());
    }

    @Test
    void appliesOfferDiscountToTheOrderTotal() {
        when(tableRepository.findByQrToken("table-qr-token")).thenReturn(Optional.of(table));
        when(orderRepository.findByIdempotencyKey("checkout-offer")).thenReturn(Optional.empty());
        when(menuItemRepository.findById(21L)).thenReturn(Optional.of(menuItem));
        com.restaurant.backend.entity.Offer offer = new com.restaurant.backend.entity.Offer();
        offer.setId(5L);
        offer.setCode("SAVE10");
        offer.setName("Save 10");
        when(offerService.calculate(eq("save10"), any(), any(), eq(OrderFulfilment.DINE_IN)))
                .thenReturn(new OfferService.DiscountCalculation(offer, new BigDecimal("2.50")));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(104L);
            return order;
        });

        OrderRequest request = request("table-qr-token", "checkout-offer", 2);
        request.setOfferCode("save10");
        OrderResponse response = orderService.createOrder(request);

        assertEquals(new BigDecimal("22.50"), response.getTotalAmount());
        assertEquals("SAVE10", response.getOfferCode());
        assertEquals(new BigDecimal("2.50"), response.getDiscountAmount());
        verify(offerService).markUsed(offer);
    }

    private DeliveryPricingService.PricingQuote quote(String finalFee) {
        return new DeliveryPricingService.PricingQuote(
                7L, 5_000, 5.0, 600, 10.0,
                new BigDecimal("20.00"), new BigDecimal("2"), 3.0,
                new BigDecimal("24.00"), BigDecimal.ZERO, new BigDecimal(finalFee),
                "INR", "TEST_PROVIDER");
    }

    private OrderRequest request(String qrToken, String idempotencyKey, int quantity) {
        OrderRequest request = new OrderRequest();
        request.setQrToken(qrToken);
        request.setIdempotencyKey(idempotencyKey);
        request.setRestaurantId(7L);
        request.setTableId(12L);
        OrderItemRequest item = new OrderItemRequest();
        item.setMenuItemId(21L);
        item.setQuantity(quantity);
        request.setItems(List.of(item));
        return request;
    }

    private Order savedOrder() {
        Order order = new Order();
        order.setId(99L);
        order.setRestaurant(table.getRestaurant());
        order.setTable(table);
        order.setTotalAmount(new BigDecimal("25.00"));
        OrderItem item = new OrderItem();
        item.setMenuItem(menuItem);
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("12.50"));
        item.setSubtotal(new BigDecimal("25.00"));
        item.setOrder(order);
        order.setItems(List.of(item));
        return order;
    }
}
