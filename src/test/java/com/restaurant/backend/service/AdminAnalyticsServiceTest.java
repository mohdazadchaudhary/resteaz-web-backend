package com.restaurant.backend.service;

import com.restaurant.backend.dto.AnalyticsDtos.OverviewResponse;
import com.restaurant.backend.dto.AnalyticsDtos.SalesResponse;
import com.restaurant.backend.entity.MenuItem;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.OrderItem;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Payroll;
import com.restaurant.backend.entity.PayrollStatus;
import com.restaurant.backend.entity.Purchase;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.repository.DeliveryRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.PaymentRepository;
import com.restaurant.backend.repository.PayrollRepository;
import com.restaurant.backend.repository.PurchaseRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminAnalyticsServiceTest {

    private OrderRepository orderRepository;
    private RestaurantTableRepository tableRepository;
    private DeliveryRepository deliveryRepository;
    private PurchaseRepository purchaseRepository;
    private PayrollRepository payrollRepository;
    private AdminAnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        tableRepository = mock(RestaurantTableRepository.class);
        deliveryRepository = mock(DeliveryRepository.class);
        purchaseRepository = mock(PurchaseRepository.class);
        payrollRepository = mock(PayrollRepository.class);
        analyticsService = new AdminAnalyticsService(
                orderRepository, mock(PaymentRepository.class), deliveryRepository,
                tableRepository, purchaseRepository, payrollRepository);
    }

    @Test
    void overviewCombinesOrdersTablesDeliveriesAndMonthlyCosts() {
        RestaurantTable table = new RestaurantTable();
        table.setId(12L);
        Order paid = order(1L, "100.00", OrderStatus.COMPLETED, PaymentStatus.SUCCESS,
                PaymentMethod.COUNTER, OrderFulfilment.DINE_IN, "9000000001");
        Order upi = order(2L, "50.00", OrderStatus.PREPARING, PaymentStatus.SUCCESS,
                PaymentMethod.UPI, OrderFulfilment.DELIVERY, "9000000002");
        Order cancelled = order(3L, "70.00", OrderStatus.CANCELLED, PaymentStatus.FAILED,
                PaymentMethod.COUNTER, OrderFulfilment.DINE_IN, null);
        Order unpaidPending = order(4L, "30.00", OrderStatus.PENDING, PaymentStatus.PENDING,
                PaymentMethod.COUNTER, OrderFulfilment.PICKUP, null);
        unpaidPending.setTable(table);
        when(orderRepository.findAll()).thenReturn(List.of(paid, upi, cancelled, unpaidPending));
        when(tableRepository.countByActiveTrue()).thenReturn(5L);
        when(deliveryRepository.countByStatusIn(any())).thenReturn(2L);

        Purchase purchase = new Purchase();
        purchase.setPurchaseDate(LocalDate.now());
        purchase.setTotalAmount(new BigDecimal("40"));
        when(purchaseRepository.findAll()).thenReturn(List.of(purchase));
        Payroll payroll = new Payroll();
        payroll.setStatus(PayrollStatus.PAID);
        payroll.setNetSalary(new BigDecimal("60"));
        when(payrollRepository.findByPayrollMonthWithEmployee(any())).thenReturn(List.of(payroll));

        OverviewResponse overview = analyticsService.getOverview();

        assertEquals(0, new BigDecimal("150.00").compareTo(overview.todayRevenue()));
        assertEquals(4, overview.totalOrders());
        assertEquals(1, overview.completedOrders());
        assertEquals(2, overview.pendingOrders());
        assertEquals(5, overview.activeTables());
        assertEquals(1, overview.occupiedTables());
        assertEquals(4, overview.availableTables());
        assertEquals(2, overview.activeDeliveryOrders());
        assertEquals(2, overview.totalCustomers());
        assertEquals(0, new BigDecimal("150.00").compareTo(overview.monthlyRevenue()));
        assertEquals(0, new BigDecimal("100.00").compareTo(overview.monthlyExpenses()));
        assertEquals(0, new BigDecimal("50.00").compareTo(overview.estimatedNetProfit()));
        assertEquals(0, new BigDecimal("75.00").compareTo(overview.averageOrderValue()));
    }

    @Test
    void salesAggregatesSeriesItemsAndBreakdowns() {
        Order order = order(1L, "80.00", OrderStatus.COMPLETED, PaymentStatus.SUCCESS,
                PaymentMethod.COUNTER, OrderFulfilment.DINE_IN, "9000000001");
        order.setCreatedAt(LocalDate.now().atTime(12, 0));
        MenuItem pizza = new MenuItem();
        pizza.setId(21L);
        pizza.setName("Pizza");
        OrderItem item = new OrderItem();
        item.setMenuItem(pizza);
        item.setQuantity(2);
        item.setSubtotal(new BigDecimal("80.00"));
        order.setItems(List.of(item));
        when(orderRepository.findByCreatedAtBetweenWithItems(any(), any()))
                .thenReturn(List.of(order), List.of());

        SalesResponse sales = analyticsService.getSales(LocalDate.now().minusDays(6), LocalDate.now());

        assertEquals(7, sales.series().size());
        assertEquals(0, new BigDecimal("80.00").compareTo(sales.revenue()));
        assertEquals(0, BigDecimal.ZERO.compareTo(sales.previousRevenue()));
        assertEquals(1, sales.orders());
        assertEquals(1, sales.topItems().size());
        assertEquals("Pizza", sales.topItems().get(0).name());
        assertEquals(2, sales.topItems().get(0).quantity());
        assertEquals("DINE_IN", sales.fulfilment().get(0).fulfilment());
        assertEquals("COUNTER", sales.payments().get(0).method());
    }

    private Order order(Long id, String total, OrderStatus status, PaymentStatus paymentStatus,
                        PaymentMethod method, OrderFulfilment fulfilment, String phone) {
        Order order = new Order();
        order.setId(id);
        order.setTotalAmount(new BigDecimal(total));
        order.setStatus(status);
        order.setPaymentStatus(paymentStatus);
        order.setPaymentMethod(method);
        order.setFulfilment(fulfilment);
        order.setCustomerPhone(phone);
        order.setCreatedAt(LocalDateTime.now());
        return order;
    }
}
