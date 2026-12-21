package com.restaurant.backend.service;

import com.restaurant.backend.dto.TableSessionDtos.PublicSessionResponse;
import com.restaurant.backend.dto.TableSessionDtos.SessionOrder;
import com.restaurant.backend.dto.TableSessionDtos.SessionResponse;
import com.restaurant.backend.dto.TableSessionDtos.SettleRequest;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.entity.TableSession;
import com.restaurant.backend.entity.TableSessionStatus;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import com.restaurant.backend.repository.TableSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Groups dine-in orders into a table session and settles the bill. A table is
 * occupied while it has an OPEN or BILL_REQUESTED session. A session can only
 * be settled with a payment method, and cannot be closed while an active order
 * has a pending UPI payment.
 */
@Service
public class TableSessionService {

    private static final List<TableSessionStatus> ACTIVE_STATUSES =
            List.of(TableSessionStatus.OPEN, TableSessionStatus.BILL_REQUESTED);

    private final TableSessionRepository sessionRepository;
    private final OrderRepository orderRepository;
    private final RestaurantTableRepository tableRepository;
    private final PaymentService paymentService;
    private final AuditLogService auditLogService;

    public TableSessionService(TableSessionRepository sessionRepository,
                               OrderRepository orderRepository,
                               RestaurantTableRepository tableRepository,
                               PaymentService paymentService,
                               AuditLogService auditLogService) {
        this.sessionRepository = sessionRepository;
        this.orderRepository = orderRepository;
        this.tableRepository = tableRepository;
        this.paymentService = paymentService;
        this.auditLogService = auditLogService;
    }

    /** Returns the table's active session, opening a new one when needed. */
    @Transactional
    public TableSession getOrOpenSession(RestaurantTable table) {
        if (table == null || table.getId() == null) {
            throw new IllegalArgumentException("Table is required to open a session");
        }
        return sessionRepository
                .findFirstByTableIdAndStatusInOrderByOpenedAtDesc(table.getId(), ACTIVE_STATUSES)
                .orElseGet(() -> {
                    TableSession session = new TableSession();
                    session.setTable(table);
                    return sessionRepository.save(session);
                });
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> getSessions(boolean activeOnly) {
        List<TableSession> sessions = activeOnly
                ? sessionRepository.findByStatusInOrderByOpenedAtDesc(ACTIVE_STATUSES)
                : sessionRepository.findAllByOrderByOpenedAtDesc();
        return sessions.stream().map(this::mapSession).toList();
    }

    @Transactional(readOnly = true)
    public SessionResponse getSession(Long id) {
        return mapSession(findSession(id));
    }

    @Transactional(readOnly = true)
    public SessionResponse getCurrentForTable(Long tableId) {
        TableSession session = sessionRepository
                .findFirstByTableIdAndStatusInOrderByOpenedAtDesc(tableId, ACTIVE_STATUSES)
                .orElseThrow(() -> new ResourceNotFoundException("No active session for table " + tableId));
        return mapSession(session);
    }

    @Transactional(readOnly = true)
    public PublicSessionResponse getPublicSession(String qrToken) {
        RestaurantTable table = findTableByQrToken(qrToken);
        TableSession session = sessionRepository
                .findFirstByTableIdAndStatusInOrderByOpenedAtDesc(table.getId(), ACTIVE_STATUSES)
                .orElseThrow(() -> new ResourceNotFoundException("No active session for this table"));
        SessionResponse mapped = mapSession(session);
        return new PublicSessionResponse(
                mapped.id(), mapped.tableId(), mapped.tableNumber(), mapped.status(),
                mapped.billTotal(), mapped.orderCount());
    }

    @Transactional
    public SessionResponse requestBill(Long sessionId) {
        TableSession session = findSession(sessionId);
        if (session.getStatus() == TableSessionStatus.BILL_REQUESTED) {
            return mapSession(session);
        }
        if (session.getStatus() != TableSessionStatus.OPEN) {
            throw new IllegalStateException("Session is already " + session.getStatus());
        }
        session.setStatus(TableSessionStatus.BILL_REQUESTED);
        TableSession saved = sessionRepository.save(session);
        auditLogService.record("REQUEST_BILL", "TABLE_SESSION", saved.getId(),
                "Table " + saved.getTable().getTableNumber());
        return mapSession(saved);
    }

    @Transactional
    public PublicSessionResponse requestBillForQr(String qrToken) {
        RestaurantTable table = findTableByQrToken(qrToken);
        TableSession session = sessionRepository
                .findFirstByTableIdAndStatusInOrderByOpenedAtDesc(table.getId(), ACTIVE_STATUSES)
                .orElseThrow(() -> new ResourceNotFoundException("No active session for this table"));
        requestBill(session.getId());
        return getPublicSession(qrToken);
    }

    @Transactional
    public SessionResponse settle(Long sessionId, SettleRequest request) {
        TableSession session = findSession(sessionId);
        if (!session.getStatus().isActive()) {
            throw new IllegalStateException("Session is already " + session.getStatus());
        }
        PaymentMethod method = parsePaymentMethod(request == null ? null : request.paymentMethod());
        String reference = request == null ? null : trimToNull(request.reference());

        List<Order> activeOrders = activeOrders(sessionId);
        if (activeOrders.isEmpty()) {
            throw new IllegalStateException("The table has no active orders to settle");
        }
        for (Order order : activeOrders) {
            if (order.getPaymentMethod() == PaymentMethod.UPI
                    && order.getPaymentStatus() == PaymentStatus.PENDING) {
                throw new IllegalStateException(
                        "UPI payment is still pending for order #" + order.getId());
            }
        }
        for (Order order : activeOrders) {
            if (order.getPaymentStatus() != PaymentStatus.SUCCESS) {
                paymentService.recordSettlementPayment(order, method, reference);
            }
        }

        BigDecimal billTotal = billTotal(activeOrders);
        session.setStatus(TableSessionStatus.SETTLED);
        session.setClosedAt(LocalDateTime.now());
        session.setSettlementMethod(method);
        session.setSettledAmount(billTotal);
        session.setSettlementReference(reference);
        TableSession saved = sessionRepository.save(session);
        auditLogService.record("SETTLE", "TABLE_SESSION", saved.getId(),
                "Table " + saved.getTable().getTableNumber() + " amount " + billTotal + " via " + method);
        return mapSession(saved);
    }

    @Transactional
    public SessionResponse cancel(Long sessionId) {
        TableSession session = findSession(sessionId);
        if (!session.getStatus().isActive()) {
            throw new IllegalStateException("Session is already " + session.getStatus());
        }
        if (!activeOrders(sessionId).isEmpty()) {
            throw new IllegalStateException(
                    "Settle or cancel every order before closing the table session");
        }
        session.setStatus(TableSessionStatus.CANCELLED);
        session.setClosedAt(LocalDateTime.now());
        TableSession saved = sessionRepository.save(session);
        auditLogService.record("CANCEL", "TABLE_SESSION", saved.getId(),
                "Table " + saved.getTable().getTableNumber());
        return mapSession(saved);
    }

    private List<Order> activeOrders(Long sessionId) {
        return orderRepository.findByTableSessionIdWithItems(sessionId).stream()
                .filter(order -> order.getStatus() != OrderStatus.CANCELLED)
                .toList();
    }

    private BigDecimal billTotal(List<Order> orders) {
        return orders.stream()
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private SessionResponse mapSession(TableSession session) {
        List<Order> orders = activeOrders(session.getId());
        BigDecimal billTotal = billTotal(orders);
        BigDecimal paidTotal = orders.stream()
                .filter(order -> order.getPaymentStatus() == PaymentStatus.SUCCESS)
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        long pendingPayments = orders.stream()
                .filter(order -> order.getPaymentStatus() != PaymentStatus.SUCCESS)
                .count();
        List<SessionOrder> orderSummaries = orders.stream()
                .map(order -> new SessionOrder(
                        order.getId(),
                        order.getStatus().name(),
                        order.getPaymentStatus().name(),
                        order.getPaymentMethod().name(),
                        order.getTotalAmount(),
                        order.getCreatedAt()))
                .toList();
        return new SessionResponse(
                session.getId(),
                session.getTable().getId(),
                session.getTable().getTableNumber(),
                session.getTable().getRestaurant().getId(),
                session.getTable().getRestaurant().getName(),
                session.getStatus().name(),
                session.getOpenedAt(),
                session.getClosedAt(),
                billTotal,
                paidTotal,
                billTotal.subtract(paidTotal).setScale(2, RoundingMode.HALF_UP),
                orders.size(),
                pendingPayments,
                session.getSettlementMethod() == null ? null : session.getSettlementMethod().name(),
                session.getSettledAmount(),
                session.getSettlementReference(),
                orderSummaries);
    }

    private TableSession findSession(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Session ID is required");
        }
        return sessionRepository.findWithTableById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Table session not found with id: " + id));
    }

    private RestaurantTable findTableByQrToken(String qrToken) {
        String token = qrToken == null ? "" : qrToken.trim();
        if (token.isEmpty()) {
            throw new IllegalArgumentException("Table QR token is required");
        }
        return tableRepository.findByQrToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid QR token"));
    }

    private PaymentMethod parsePaymentMethod(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Payment method is required to settle a bill");
        }
        try {
            return PaymentMethod.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported payment method: " + value);
        }
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
