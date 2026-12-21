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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TableSessionServiceTest {

    private TableSessionRepository sessionRepository;
    private OrderRepository orderRepository;
    private PaymentService paymentService;
    private TableSessionService tableSessionService;
    private RestaurantTable table;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(TableSessionRepository.class);
        orderRepository = mock(OrderRepository.class);
        paymentService = mock(PaymentService.class);
        tableSessionService = new TableSessionService(
                sessionRepository, orderRepository, mock(RestaurantTableRepository.class),
                paymentService, mock(AuditLogService.class));
        when(sessionRepository.save(any(TableSession.class))).thenAnswer(invocation -> {
            TableSession session = invocation.getArgument(0);
            if (session.getId() == null) session.setId(9L);
            return session;
        });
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
