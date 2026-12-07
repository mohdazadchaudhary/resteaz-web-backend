package com.restaurant.backend.service;

import com.restaurant.backend.dto.AnalyticsDtos.CustomerSummary;
import com.restaurant.backend.dto.AnalyticsDtos.FulfilmentBreakdown;
import com.restaurant.backend.dto.AnalyticsDtos.ItemSales;
import com.restaurant.backend.dto.AnalyticsDtos.OverviewResponse;
import com.restaurant.backend.dto.AnalyticsDtos.PaymentBreakdown;
import com.restaurant.backend.dto.AnalyticsDtos.PaymentSummary;
import com.restaurant.backend.dto.AnalyticsDtos.SalesPoint;
import com.restaurant.backend.dto.AnalyticsDtos.SalesResponse;
import com.restaurant.backend.entity.DeliveryStatus;
import com.restaurant.backend.entity.MenuItem;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.OrderItem;
import com.restaurant.backend.entity.OrderStatus;
import com.restaurant.backend.entity.Payment;
import com.restaurant.backend.entity.PaymentMethod;
import com.restaurant.backend.entity.PaymentStatus;
import com.restaurant.backend.entity.Payroll;
import com.restaurant.backend.entity.PayrollStatus;
import com.restaurant.backend.entity.Purchase;
import com.restaurant.backend.repository.DeliveryRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.PaymentRepository;
import com.restaurant.backend.repository.PayrollRepository;
import com.restaurant.backend.repository.PurchaseRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Business analytics computed from real database records.
 *
 * <p>Revenue rule: a non-cancelled order counts when its payment succeeded or
 * when it was completed (covers counter orders settled at completion). Expenses
 * are received purchases in the period plus <em>paid</em> payroll for the month.
 * The net profit is therefore an estimate, not an accounting figure.</p>
 */
@Service
public class AdminAnalyticsService {

    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES = List.of(
            OrderStatus.PENDING, OrderStatus.CONFIRMED,
            OrderStatus.PREPARING, OrderStatus.READY);
    private static final List<DeliveryStatus> ACTIVE_DELIVERY_STATUSES = List.of(
            DeliveryStatus.PENDING, DeliveryStatus.ASSIGNED,
            DeliveryStatus.EN_ROUTE, DeliveryStatus.PICKED_UP);
    private static final int MAX_RANGE_DAYS = 366;

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final DeliveryRepository deliveryRepository;
    private final RestaurantTableRepository tableRepository;
    private final PurchaseRepository purchaseRepository;
    private final PayrollRepository payrollRepository;

    public AdminAnalyticsService(OrderRepository orderRepository,
                                 PaymentRepository paymentRepository,
                                 DeliveryRepository deliveryRepository,
                                 RestaurantTableRepository tableRepository,
                                 PurchaseRepository purchaseRepository,
                                 PayrollRepository payrollRepository) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.deliveryRepository = deliveryRepository;
        this.tableRepository = tableRepository;
        this.purchaseRepository = purchaseRepository;
        this.payrollRepository = payrollRepository;
    }

    @Transactional(readOnly = true)
    public OverviewResponse getOverview() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime todayEnd = today.plusDays(1).atStartOfDay();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);
        LocalDateTime monthFrom = monthStart.atStartOfDay();
        LocalDateTime monthTo = monthStart.plusMonths(1).atStartOfDay();

        List<Order> orders = orderRepository.findAll();
        List<Order> todayOrders = orders.stream().filter(order -> inRange(order, todayStart, todayEnd)).toList();
        List<Order> monthOrders = orders.stream().filter(order -> inRange(order, monthFrom, monthTo)).toList();
        List<Order> revenueOrders = orders.stream().filter(AdminAnalyticsService::countsAsRevenue).toList();

        BigDecimal todayRevenue = revenueOf(todayOrders);
        BigDecimal monthRevenue = revenueOf(monthOrders);
        BigDecimal allRevenue = revenueOf(revenueOrders);
        BigDecimal averageOrderValue = revenueOrders.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : allRevenue.divide(BigDecimal.valueOf(revenueOrders.size()), 2, RoundingMode.HALF_UP);

        long completedOrders = orders.stream().filter(order -> order.getStatus() == OrderStatus.COMPLETED).count();
        long pendingOrders = orders.stream().filter(order -> ACTIVE_ORDER_STATUSES.contains(order.getStatus())).count();
        Set<Long> occupiedTableIds = orders.stream()
                .filter(order -> ACTIVE_ORDER_STATUSES.contains(order.getStatus()))
                .map(Order::getTable)
                .filter(Objects::nonNull)
                .map(table -> table.getId())
                .collect(Collectors.toSet());
        long activeTables = tableRepository.countByActiveTrue();
        long availableTables = Math.max(0, activeTables - occupiedTableIds.size());
        long activeDeliveries = deliveryRepository.countByStatusIn(ACTIVE_DELIVERY_STATUSES);
        long customers = orders.stream()
                .map(Order::getCustomerPhone)
                .filter(phone -> phone != null && !phone.isBlank())
                .distinct()
                .count();

        BigDecimal expenses = purchaseExpenses(monthStart, monthEnd)
                .add(payrollExpenses(YearMonth.from(today).toString()))
                .setScale(2, RoundingMode.HALF_UP);

        return new OverviewResponse(
                todayRevenue,
                orders.size(),
                completedOrders,
                pendingOrders,
                averageOrderValue,
                activeTables,
                occupiedTableIds.size(),
                availableTables,
                activeDeliveries,
                customers,
                monthRevenue,
                expenses,
                monthRevenue.subtract(expenses).setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional(readOnly = true)
    public SalesResponse getSales(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("The start date must be before the end date");
        }
        long days = ChronoUnit.DAYS.between(start, end);
        if (days > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("The sales range must be at most " + MAX_RANGE_DAYS + " days");
        }
        LocalDate previousTo = start.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days);

        List<Order> orders = orderRepository.findByCreatedAtBetweenWithItems(
                start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        List<Order> revenueOrders = orders.stream().filter(AdminAnalyticsService::countsAsRevenue).toList();
        BigDecimal revenue = revenueOf(revenueOrders);

        List<Order> previousOrders = orderRepository.findByCreatedAtBetweenWithItems(
                previousFrom.atStartOfDay(), previousTo.plusDays(1).atStartOfDay());
        BigDecimal previousRevenue = revenueOf(previousOrders);
        BigDecimal changePercent;
        if (previousRevenue.signum() == 0) {
            changePercent = revenue.signum() == 0
                    ? BigDecimal.ZERO.setScale(2)
                    : BigDecimal.valueOf(100).setScale(2);
        } else {
            changePercent = revenue.subtract(previousRevenue)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(previousRevenue, 2, RoundingMode.HALF_UP);
        }

        Map<LocalDate, BigDecimal> revenueByDay = new TreeMap<>();
        Map<LocalDate, Long> ordersByDay = new TreeMap<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            revenueByDay.put(day, BigDecimal.ZERO);
            ordersByDay.put(day, 0L);
        }
        for (Order order : revenueOrders) {
            LocalDate day = order.getCreatedAt().toLocalDate();
            revenueByDay.merge(day, order.getTotalAmount(), BigDecimal::add);
            ordersByDay.merge(day, 1L, Long::sum);
        }
        List<SalesPoint> series = revenueByDay.entrySet().stream()
                .map(entry -> new SalesPoint(entry.getKey(),
                        entry.getValue().setScale(2, RoundingMode.HALF_UP),
                        ordersByDay.getOrDefault(entry.getKey(), 0L)))
                .toList();

        Map<Long, ItemAggregate> itemAggregates = aggregateItems(revenueOrders);
        List<ItemSales> topItems = itemAggregates.values().stream()
                .sorted(Comparator.comparing((ItemAggregate aggregate) -> aggregate.revenue).reversed())
                .limit(5)
                .map(ItemAggregate::toResponse)
                .toList();
        List<ItemSales> leastItems = itemAggregates.values().stream()
                .sorted(Comparator.comparing((ItemAggregate aggregate) -> aggregate.revenue))
                .limit(5)
                .map(ItemAggregate::toResponse)
                .toList();

        Map<PaymentMethod, List<Order>> byPaymentMethod = revenueOrders.stream()
                .collect(Collectors.groupingBy(Order::getPaymentMethod));
        List<PaymentBreakdown> payments = byPaymentMethod.entrySet().stream()
                .map(entry -> new PaymentBreakdown(entry.getKey().name(), entry.getValue().size(),
                        entry.getValue().stream().map(Order::getTotalAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add)
                                .setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(PaymentBreakdown::method))
                .toList();

        Map<OrderFulfilment, List<Order>> byFulfilment = revenueOrders.stream()
                .collect(Collectors.groupingBy(AdminAnalyticsService::fulfilmentOf));
        List<FulfilmentBreakdown> fulfilment = byFulfilment.entrySet().stream()
                .map(entry -> new FulfilmentBreakdown(entry.getKey().name(), entry.getValue().size(),
                        entry.getValue().stream().map(Order::getTotalAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add)
                                .setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(FulfilmentBreakdown::fulfilment))
                .toList();

        BigDecimal averageOrderValue = revenueOrders.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : revenue.divide(BigDecimal.valueOf(revenueOrders.size()), 2, RoundingMode.HALF_UP);

        return new SalesResponse(start, end, previousFrom, previousTo, revenue, previousRevenue,
                changePercent, revenueOrders.size(), averageOrderValue, series,
                topItems, leastItems, payments, fulfilment);
    }

    @Transactional(readOnly = true)
    public List<CustomerSummary> getCustomers() {
        Map<String, List<Order>> byPhone = new LinkedHashMap<>();
        for (Order order : orderRepository.findAll()) {
            String phone = order.getCustomerPhone();
            if (phone != null && !phone.isBlank()) {
                byPhone.computeIfAbsent(phone, key -> new ArrayList<>()).add(order);
            }
        }
        return byPhone.values().stream()
                .map(customerOrders -> {
                    Order latest = customerOrders.stream()
                            .max(Comparator.comparing(Order::getCreatedAt))
                            .orElseThrow();
                    BigDecimal spent = customerOrders.stream()
                            .filter(AdminAnalyticsService::countsAsRevenue)
                            .map(Order::getTotalAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);
                    return new CustomerSummary(
                            latest.getCustomerName() == null ? "Guest" : latest.getCustomerName(),
                            latest.getCustomerPhone(),
                            customerOrders.size(),
                            spent,
                            latest.getCreatedAt());
                })
                .sorted(Comparator.comparing(CustomerSummary::totalSpent).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentSummary> getPayments() {
        return paymentRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toPaymentSummary)
                .toList();
    }

    private PaymentSummary toPaymentSummary(Payment payment) {
        return new PaymentSummary(
                payment.getId(),
                payment.getOrder().getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getMethod().name(),
                payment.getProvider(),
                payment.getStatus().name(),
                payment.getProviderPaymentId(),
                payment.getCreatedAt());
    }

    private Map<Long, ItemAggregate> aggregateItems(List<Order> orders) {
        Map<Long, ItemAggregate> aggregates = new HashMap<>();
        for (Order order : orders) {
            for (OrderItem orderItem : order.getItems()) {
                MenuItem menuItem = orderItem.getMenuItem();
                ItemAggregate aggregate = aggregates.computeIfAbsent(
                        menuItem.getId(), id -> new ItemAggregate(id, menuItem.getName()));
                aggregate.quantity += orderItem.getQuantity();
                aggregate.revenue = aggregate.revenue.add(orderItem.getSubtotal());
            }
        }
        return aggregates;
    }

    private BigDecimal purchaseExpenses(LocalDate from, LocalDate to) {
        return purchaseRepository.findAll().stream()
                .filter(purchase -> purchase.getPurchaseDate() != null
                        && !purchase.getPurchaseDate().isBefore(from)
                        && !purchase.getPurchaseDate().isAfter(to))
                .map(Purchase::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal payrollExpenses(String month) {
        return payrollRepository.findByPayrollMonthWithEmployee(month).stream()
                .filter(payroll -> payroll.getStatus() == PayrollStatus.PAID)
                .map(Payroll::getNetSalary)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean inRange(Order order, LocalDateTime from, LocalDateTime to) {
        return order.getCreatedAt() != null
                && !order.getCreatedAt().isBefore(from)
                && order.getCreatedAt().isBefore(to);
    }

    private static boolean countsAsRevenue(Order order) {
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return false;
        }
        return order.getPaymentStatus() == PaymentStatus.SUCCESS
                || order.getStatus() == OrderStatus.COMPLETED;
    }

    private static BigDecimal revenueOf(List<Order> orders) {
        return orders.stream()
                .filter(AdminAnalyticsService::countsAsRevenue)
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static OrderFulfilment fulfilmentOf(Order order) {
        return order.getFulfilment() == null ? OrderFulfilment.DINE_IN : order.getFulfilment();
    }

    private static final class ItemAggregate {
        private final Long menuItemId;
        private final String name;
        private long quantity;
        private BigDecimal revenue = BigDecimal.ZERO;

        private ItemAggregate(Long menuItemId, String name) {
            this.menuItemId = menuItemId;
            this.name = name;
        }

        private ItemSales toResponse() {
            return new ItemSales(menuItemId, name, quantity,
                    revenue.setScale(2, RoundingMode.HALF_UP));
        }
    }
}
