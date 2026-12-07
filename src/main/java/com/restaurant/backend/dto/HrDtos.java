package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Request/response payloads for employees, attendance, payroll and advances.
 */
public final class HrDtos {

    private HrDtos() {
    }

    public record EmployeeRequest(String employeeCode, String name, String phone, String email,
                                  String designation, String department, LocalDate joiningDate,
                                  BigDecimal monthlySalary, Long branchId, String emergencyContact) {
    }

    public record EmployeeStatusRequest(String status) {
    }

    public record EmployeeResponse(Long id, String employeeCode, String name, String phone,
                                   String email, String designation, String department,
                                   LocalDate joiningDate, String status, BigDecimal monthlySalary,
                                   Long branchId, String branchName, String emergencyContact) {
    }

    public record AttendanceRequest(Long employeeId, LocalDate date, String status,
                                    LocalTime checkIn, LocalTime checkOut,
                                    BigDecimal overtimeHours, String notes) {
    }

    public record AttendanceResponse(Long id, Long employeeId, String employeeName, LocalDate date,
                                     String status, LocalTime checkIn, LocalTime checkOut,
                                     BigDecimal workedHours, BigDecimal overtimeHours,
                                     String notes) {
    }

    public record AttendanceSummary(Long employeeId, String employeeName, String month,
                                    int presentDays, int absentDays, int leaveDays,
                                    int halfDays, BigDecimal overtimeHours,
                                    BigDecimal totalWorkedHours) {
    }

    public record PayrollGenerateRequest(String month, Long employeeId) {
    }

    public record PayrollResponse(Long id, Long employeeId, String employeeName, String month,
                                  BigDecimal basicSalary, BigDecimal allowances,
                                  BigDecimal overtimeAmount, BigDecimal deductions,
                                  BigDecimal advanceDeduction, BigDecimal netSalary,
                                  String status, LocalDateTime generatedAt,
                                  LocalDateTime paidAt) {
    }

    public record AdvanceRequest(Long employeeId, BigDecimal amount, LocalDate advanceDate,
                                 String note) {
    }

    public record AdvanceResponse(Long id, Long employeeId, String employeeName,
                                  BigDecimal amount, LocalDate advanceDate, String note,
                                  boolean recovered, Long payrollId) {
    }

    public record PayrollSummary(String month, int payrollCount, BigDecimal grossTotal,
                                 BigDecimal netTotal, BigDecimal pendingTotal,
                                 BigDecimal paidTotal) {
    }

    public record HrOverviewResponse(long activeEmployees, long totalEmployees,
                                     BigDecimal monthlyPayrollTotal,
                                     BigDecimal pendingPayrollTotal, int attendanceToday,
                                     int absentToday, BigDecimal outstandingAdvances,
                                     List<PayrollResponse> recentPayroll) {
    }
}
