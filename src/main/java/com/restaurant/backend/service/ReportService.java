package com.restaurant.backend.service;

import com.restaurant.backend.entity.Attendance;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.entity.Order;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.entity.Payroll;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.OrderRepository;
import com.restaurant.backend.repository.PayrollRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builds report tables once; CSV, PDF and Excel exporters all render the same
 * data. Every row comes from persisted records.
 */
@Service
public class ReportService {

    private final OrderRepository orderRepository;
    private final GroceryItemRepository groceryItemRepository;
    private final PayrollRepository payrollRepository;
    private final AttendanceRepository attendanceRepository;

    public ReportService(OrderRepository orderRepository,
                         GroceryItemRepository groceryItemRepository,
                         PayrollRepository payrollRepository,
                         AttendanceRepository attendanceRepository) {
        this.orderRepository = orderRepository;
        this.groceryItemRepository = groceryItemRepository;
        this.payrollRepository = payrollRepository;
        this.attendanceRepository = attendanceRepository;
    }

    @Transactional(readOnly = true)
    public ReportTable salesReport(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("The start date must be before the end date");
        }
        List<Order> orders = orderRepository.findByCreatedAtBetweenWithItems(
                start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        List<List<Object>> rows = new ArrayList<>();
        for (Order order : orders) {
            rows.add(values(
                    order.getId(),
                    order.getCreatedAt(),
                    order.getFulfilment() == null ? OrderFulfilment.DINE_IN : order.getFulfilment(),
                    order.getStatus(),
                    order.getPaymentMethod(),
                    order.getPaymentStatus(),
                    order.getTable() == null ? null : order.getTable().getTableNumber(),
                    order.getDeliveryAddress(),
                    order.getTotalAmount()));
        }
        return new ReportTable("Sales report", "Sales", List.of(
                "orderId", "createdAt", "fulfilment", "status", "paymentMethod",
                "paymentStatus", "tableNumber", "deliveryAddress", "totalAmount"), rows);
    }

    @Transactional(readOnly = true)
    public ReportTable inventoryReport() {
        List<List<Object>> rows = new ArrayList<>();
        for (GroceryItem item : groceryItemRepository.findAll()) {
            rows.add(values(
                    item.getId(),
                    item.getName(),
                    item.getCategory(),
                    item.getUnit(),
                    item.getStockQuantity(),
                    item.getMinimumStock(),
                    item.getPurchasePrice(),
                    item.getStockQuantity().multiply(item.getPurchasePrice()),
                    item.getExpiryDate(),
                    item.isLowStock()));
        }
        return new ReportTable("Inventory valuation", "Inventory", List.of(
                "itemId", "name", "category", "unit", "stock", "minimumStock",
                "unitPrice", "stockValue", "expiryDate", "lowStock"), rows);
    }

    @Transactional(readOnly = true)
    public ReportTable payrollReport(String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        List<List<Object>> rows = new ArrayList<>();
        for (Payroll payroll : payrollRepository.findByPayrollMonthWithEmployee(period.label())) {
            Employee employee = payroll.getEmployee();
            rows.add(values(
                    payroll.getId(),
                    employee.getEmployeeCode(),
                    employee.getName(),
                    payroll.getPayrollMonth(),
                    payroll.getBasicSalary(),
                    payroll.getAllowances(),
                    payroll.getOvertimeAmount(),
                    payroll.getDeductions(),
                    payroll.getAdvanceDeduction(),
                    payroll.getNetSalary(),
                    payroll.getStatus(),
                    payroll.getGeneratedAt(),
                    payroll.getPaidAt()));
        }
        return new ReportTable("Payroll register " + period.label(), "Payroll", List.of(
                "payrollId", "employeeCode", "employeeName", "month", "basicSalary",
                "allowances", "overtimeAmount", "deductions", "advanceDeduction",
                "netSalary", "status", "generatedAt", "paidAt"), rows);
    }

    @Transactional(readOnly = true)
    public ReportTable attendanceReport(Long employeeId, String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        List<Attendance> records = employeeId == null
                ? attendanceRepository.findByAttendanceDateBetweenOrderByAttendanceDateDesc(
                        period.from(), period.to())
                : attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        employeeId, period.from(), period.to());
        List<List<Object>> rows = new ArrayList<>();
        for (Attendance attendance : records) {
            rows.add(values(
                    attendance.getId(),
                    attendance.getEmployee().getEmployeeCode(),
                    attendance.getEmployee().getName(),
                    attendance.getAttendanceDate(),
                    attendance.getStatus(),
                    attendance.getCheckIn(),
                    attendance.getCheckOut(),
                    attendance.workedHours(),
                    attendance.getOvertimeHours(),
                    attendance.getNotes()));
        }
        return new ReportTable("Attendance register " + period.label(), "Attendance", List.of(
                "attendanceId", "employeeCode", "employeeName", "date", "status",
                "checkIn", "checkOut", "workedHours", "overtimeHours", "notes"), rows);
    }

    public String salesCsv(LocalDate from, LocalDate to) {
        return salesReport(from, to).toCsv();
    }

    public String inventoryCsv() {
        return inventoryReport().toCsv();
    }

    public String payrollCsv(String month) {
        return payrollReport(month).toCsv();
    }

    public String attendanceCsv(Long employeeId, String month) {
        return attendanceReport(employeeId, month).toCsv();
    }

    private static List<Object> values(Object... values) {
        return Arrays.asList(values);
    }

    /**
     * Renderer-neutral tabular report. Headers and rows are reused by every
     * export format.
     */
    public record ReportTable(String title, String sheetName, List<String> headers,
                              List<List<Object>> rows) {

        public String toCsv() {
            StringBuilder csv = new StringBuilder(line(headers));
            for (List<Object> row : rows) {
                csv.append(line(row));
            }
            return csv.toString();
        }

        private static String line(List<?> values) {
            StringBuilder line = new StringBuilder();
            for (int index = 0; index < values.size(); index++) {
                if (index > 0) {
                    line.append(',');
                }
                line.append(escape(values.get(index)));
            }
            return line.append('\n').toString();
        }

        private static String escape(Object value) {
            if (value == null) {
                return "";
            }
            String text = value instanceof BigDecimal decimal
                    ? decimal.toPlainString()
                    : String.valueOf(value);
            if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
                return '"' + text.replace("\"", "\"\"") + '"';
            }
            return text;
        }
    }
}
