package com.restaurant.backend.service;

import com.restaurant.backend.dto.TableSessionDtos.SessionResponse;
import com.restaurant.backend.dto.TableSessionDtos.SettleRequest;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.entity.TableSession;
import com.restaurant.backend.entity.TableSessionStatus;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import com.restaurant.backend.repository.TableSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TableSessionServiceTest {

    private TableSessionRepository sessionRepository;
    private OrderRepository orderRepository;
    private RestaurantTableRepository tableRepository;
    private PaymentService paymentService;
    private TableSessionService tableSessionService;
    private RestaurantTable table;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(TableSessionRepository.class);
        orderRepository = mock(OrderRepository.class);
        tableRepository = mock(RestaurantTableRepository.class);
        paymentService = mock(PaymentService.class);
        tableSessionService = new TableSessionService(
                sessionRepository, orderRepository, tableRepository,
                paymentService, mock(AuditLogService.class));
        when(sessionRepository.save(any(TableSession.class))).thenAnswer(invocation -> {
            TableSession session = invocation.getArgument(0);
            if (session.getId() == null) session.setId(9L);
            return session;
        });
        doAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setPaymentStatus(PaymentStatus.SUCCESS);
            return null;
        }).when(paymentService).recordSettlementPayment(any(), any(), any());
        Restaurant restaurant = new Restaurant();
        restaurant.setId(7L);
        restaurant.setName("Test Restaurant");
        table = new RestaurantTable();
        table.setId(12L);
        table.setTableNumber("T1");
        table.setRestaurant(restaurant);
    }

    @Test
    void getOrOpenSessionReusesTheActiveSession() {
        TableSession existing = session(TableSessionStatus.OPEN);
        when(sessionRepository.findFirstByTableIdAndStatusInOrderByOpenedAtDesc(any(), any()))
                .thenReturn(Optional.of(existing));

        TableSession result = tableSessionService.getOrOpenSession(table);

        assertEquals(9L, result.getId());
        verify(sessionRepository, never()).save(any(TableSession.class));
    }

    @Test
    void getOrOpenSessionCreatesOneWhenNoneExists() {
        when(sessionRepository.findFirstByTableIdAndStatusInOrderByOpenedAtDesc(any(), any()))
                .thenReturn(Optional.empty());

        TableSession result = tableSessionService.getOrOpenSession(table);

        assertEquals(9L, result.getId());
        assertEquals(table, result.getTable());
        verify(sessionRepository).save(any(TableSession.class));
    }

    @Test
    void requestBillMovesTheSessionToBillRequested() {
        TableSession session = session(TableSessionStatus.OPEN);
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));

        SessionResponse response = tableSessionService.requestBill(9L);

        assertEquals("BILL_REQUESTED", response.status());
    }

    @Test
    void settleRecordsPaymentsForUnpaidOrdersAndClosesTheSession() {
        TableSession session = session(TableSessionStatus.BILL_REQUESTED);
        Order counterOrder = order(101L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "100.00");
        Order paidUpiOrder = order(102L, PaymentMethod.UPI, PaymentStatus.SUCCESS, "50.00");
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L))
                .thenReturn(List.of(counterOrder, paidUpiOrder));

        SessionResponse response = tableSessionService.settle(
                9L, new SettleRequest("COUNTER", "REF-1"));

        assertEquals("SETTLED", response.status());
        assertEquals(0, new BigDecimal("150.00").compareTo(response.settledAmount()));
        assertNotNull(response.closedAt());
        verify(paymentService).recordSettlementPayment(counterOrder, PaymentMethod.COUNTER, "REF-1");
        verify(paymentService, never()).recordSettlementPayment(paidUpiOrder, PaymentMethod.COUNTER, "REF-1");
    }

    @Test
    void settleBlocksPendingUpiPayments() {
        TableSession session = session(TableSessionStatus.BILL_REQUESTED);
        Order pendingUpi = order(101L, PaymentMethod.UPI, PaymentStatus.PENDING, "100.00");
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of(pendingUpi));

        assertThrows(IllegalStateException.class, () ->
                tableSessionService.settle(9L, new SettleRequest("COUNTER", null)));
        verify(paymentService, never()).recordSettlementPayment(any(), any(), any());
    }

    @Test
    void settleRequiresAtLeastOneActiveOrder() {
        TableSession session = session(TableSessionStatus.BILL_REQUESTED);
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of());

        assertThrows(IllegalStateException.class, () ->
                tableSessionService.settle(9L, new SettleRequest("COUNTER", null)));
    }

    @Test
    void cancelIsBlockedWhileActiveOrdersRemain() {
        TableSession session = session(TableSessionStatus.OPEN);
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L))
                .thenReturn(List.of(order(101L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "100.00")));

        assertThrows(IllegalStateException.class, () -> tableSessionService.cancel(9L));
    }

    @Test
    void cancelClosesAnEmptySession() {
        TableSession session = session(TableSessionStatus.OPEN);
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of());

        SessionResponse response = tableSessionService.cancel(9L);

        assertEquals("CANCELLED", response.status());
    }

    @Test
    void partialSettlementKeepsTheSessionOpen() {
        TableSession session = session(TableSessionStatus.BILL_REQUESTED);
        Order first = order(101L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "100.00");
        Order second = order(102L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "50.00");
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of(first, second));

        SessionResponse response = tableSessionService.settleOrders(9L, List.of(101L),
                new SettleRequest("COUNTER", "PART-1"));

        assertEquals("BILL_REQUESTED", response.status());
        assertEquals(0, new BigDecimal("150.00").compareTo(response.billTotal()));
        assertEquals(0, new BigDecimal("100.00").compareTo(response.paidTotal()));
        assertEquals(0, new BigDecimal("50.00").compareTo(response.balanceDue()));
        verify(paymentService).recordSettlementPayment(first, PaymentMethod.COUNTER, "PART-1");
        verify(paymentService, never()).recordSettlementPayment(second, PaymentMethod.COUNTER, "PART-1");
    }

    @Test
    void settlingEveryOrderClosesTheSession() {
        TableSession session = session(TableSessionStatus.BILL_REQUESTED);
        Order first = order(101L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "100.00");
        Order second = order(102L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "50.00");
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of(first, second));

        SessionResponse response = tableSessionService.settleOrders(9L, List.of(101L, 102L),
                new SettleRequest("UPI", "FULL-1"));

        assertEquals("SETTLED", response.status());
        assertNotNull(response.closedAt());
        assertEquals(0, new BigDecimal("150.00").compareTo(response.settledAmount()));
    }

    @Test
    void transferMovesTheSessionAndItsOrders() {
        TableSession session = session(TableSessionStatus.OPEN);
        RestaurantTable target = new RestaurantTable();
        target.setId(13L);
        target.setTableNumber("T2");
        target.setRestaurant(table.getRestaurant());
        target.setActive(true);
        Order order = order(101L, PaymentMethod.COUNTER, PaymentStatus.PENDING, "100.00");
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(tableRepository.findById(13L)).thenReturn(Optional.of(target));
        when(sessionRepository.findFirstByTableIdAndStatusInOrderByOpenedAtDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(orderRepository.findByTableSessionIdWithItems(9L)).thenReturn(List.of(order));

        SessionResponse response = tableSessionService.transfer(9L, 13L);

        assertEquals(13L, response.tableId());
        assertEquals("T2", response.tableNumber());
        assertEquals(target, session.getTable());
        assertEquals(target, order.getTable());
        verify(orderRepository).saveAll(List.of(order));
    }

    @Test
    void transferRejectsATableWithAnActiveSession() {
        TableSession session = session(TableSessionStatus.OPEN);
        RestaurantTable target = new RestaurantTable();
        target.setId(13L);
        target.setActive(true);
        when(sessionRepository.findWithTableById(9L)).thenReturn(Optional.of(session));
        when(tableRepository.findById(13L)).thenReturn(Optional.of(target));
        when(sessionRepository.findFirstByTableIdAndStatusInOrderByOpenedAtDesc(any(), any()))
                .thenReturn(Optional.of(session(TableSessionStatus.OPEN)));

        assertThrows(IllegalStateException.class, () -> tableSessionService.transfer(9L, 13L));
    }

    private TableSession session(TableSessionStatus status) {
        TableSession session = new TableSession();
        session.setId(9L);
        session.setTable(table);
        session.setStatus(status);
        session.setOpenedAt(LocalDateTime.now().minusHours(1));
        return session;
    }

    private Order order(Long id, PaymentMethod method, PaymentStatus paymentStatus, String total) {
        Order order = new Order();
        order.setId(id);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setPaymentMethod(method);
        order.setPaymentStatus(paymentStatus);
        order.setTotalAmount(new BigDecimal(total));
        order.setCreatedAt(LocalDateTime.now());
        return order;
    }
}
