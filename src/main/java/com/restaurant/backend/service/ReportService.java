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
import java.util.List;

/**
 * CSV report generation for the admin exports. All rows come from persisted
 * data; no sample rows are generated.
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
    public String salesCsv(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("The start date must be before the end date");
        }
        List<Order> orders = orderRepository.findByCreatedAtBetweenWithItems(
                start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        StringBuilder csv = new StringBuilder(
                "orderId,createdAt,fulfilment,status,paymentMethod,paymentStatus,tableNumber,deliveryAddress,totalAmount\n");
        for (Order order : orders) {
            csv.append(row(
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
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public String inventoryCsv() {
        StringBuilder csv = new StringBuilder(
                "itemId,name,category,unit,stock,minimumStock,unitPrice,stockValue,expiryDate,lowStock\n");
        for (GroceryItem item : groceryItemRepository.findAll()) {
            csv.append(row(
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
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public String payrollCsv(String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        StringBuilder csv = new StringBuilder(
                "payrollId,employeeCode,employeeName,month,basicSalary,allowances,overtimeAmount,deductions,advanceDeduction,netSalary,status,generatedAt,paidAt\n");
        for (Payroll payroll : payrollRepository.findByPayrollMonthWithEmployee(period.label())) {
            Employee employee = payroll.getEmployee();
            csv.append(row(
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
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public String attendanceCsv(Long employeeId, String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        List<Attendance> records = employeeId == null
                ? attendanceRepository.findByAttendanceDateBetweenOrderByAttendanceDateDesc(
                        period.from(), period.to())
                : attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        employeeId, period.from(), period.to());
        StringBuilder csv = new StringBuilder(
                "attendanceId,employeeCode,employeeName,date,status,checkIn,checkOut,workedHours,overtimeHours,notes\n");
        for (Attendance attendance : records) {
            csv.append(row(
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
        return csv.toString();
    }

    private static String row(Object... values) {
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                line.append(',');
            }
            line.append(escape(values[index]));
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
