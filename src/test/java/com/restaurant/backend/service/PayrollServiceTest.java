package com.restaurant.backend.service;

import com.restaurant.backend.dto.HrDtos.PayrollGenerateRequest;
import com.restaurant.backend.dto.HrDtos.PayrollResponse;
import com.restaurant.backend.entity.Attendance;
import com.restaurant.backend.entity.AttendanceStatus;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.entity.EmployeeStatus;
import com.restaurant.backend.entity.Payroll;
import com.restaurant.backend.entity.SalaryAdvance;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.EmployeeRepository;
import com.restaurant.backend.repository.PayrollRepository;
import com.restaurant.backend.repository.SalaryAdvanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayrollServiceTest {

    private PayrollRepository payrollRepository;
    private EmployeeRepository employeeRepository;
    private AttendanceRepository attendanceRepository;
    private SalaryAdvanceRepository advanceRepository;
    private PayrollService payrollService;
    private Employee employee;

    @BeforeEach
    void setUp() {
        payrollRepository = mock(PayrollRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        attendanceRepository = mock(AttendanceRepository.class);
        advanceRepository = mock(SalaryAdvanceRepository.class);
        payrollService = new PayrollService(
                payrollRepository, employeeRepository, attendanceRepository, advanceRepository,
                mock(AuditLogService.class),
                new BigDecimal("10"), new BigDecimal("100"), new BigDecimal("50"));
        employee = new Employee();
        employee.setId(3L);
        employee.setName("Asha");
        employee.setEmployeeCode("EMP-3");
        employee.setStatus(EmployeeStatus.ACTIVE);
        employee.setMonthlySalary(new BigDecimal("10000"));
        when(employeeRepository.findById(3L)).thenReturn(Optional.of(employee));
        when(payrollRepository.save(any(Payroll.class))).thenAnswer(invocation -> {
            Payroll payroll = invocation.getArgument(0);
            if (payroll.getId() == null) payroll.setId(11L);
            return payroll;
        });
    }

    @Test
    void generatesPayrollFromConfiguredAllowanceOvertimeAndAbsencePolicy() {
        when(payrollRepository.existsByEmployeeIdAndPayrollMonth(3L, "2026-12")).thenReturn(false);
        when(attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                3L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(attendance(AttendanceStatus.ABSENT, "0"),
                        attendance(AttendanceStatus.PRESENT, "2")));
        SalaryAdvance advance = new SalaryAdvance();
        advance.setId(21L);
        advance.setEmployee(employee);
        advance.setAmount(new BigDecimal("500"));
        when(advanceRepository.findByEmployeeIdAndRecoveredFalse(3L)).thenReturn(List.of(advance));

        PayrollResponse response = payrollService
                .generatePayroll(new PayrollGenerateRequest("2026-12", 3L)).get(0);

        // 10000 basic + 1000 allowance + 200 overtime - 50 absence - 500 advance
        assertEquals(0, new BigDecimal("10650.00").compareTo(response.netSalary()));
        assertEquals(0, new BigDecimal("500").compareTo(response.advanceDeduction()));
        assertEquals("PENDING", response.status());
        assertTrue(advance.isRecovered());
        verify(advanceRepository).save(advance);
    }

    @Test
    void doesNotDeductAbsencesWhenNoPolicyIsConfigured() {
        PayrollService noDeductionService = new PayrollService(
                payrollRepository, employeeRepository, attendanceRepository, advanceRepository,
                mock(AuditLogService.class),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        when(payrollRepository.existsByEmployeeIdAndPayrollMonth(3L, "2026-12")).thenReturn(false);
        when(attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                3L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(attendance(AttendanceStatus.ABSENT, "0")));
        when(advanceRepository.findByEmployeeIdAndRecoveredFalse(3L)).thenReturn(List.of());

        PayrollResponse response = noDeductionService
                .generatePayroll(new PayrollGenerateRequest("2026-12", 3L)).get(0);

        assertEquals(0, new BigDecimal("10000.00").compareTo(response.netSalary()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.deductions()));
    }

    @Test
    void rejectsDuplicatePayrollForTheSameEmployeeAndMonth() {
        when(payrollRepository.existsByEmployeeIdAndPayrollMonth(3L, "2026-12")).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> payrollService
                .generatePayroll(new PayrollGenerateRequest("2026-12", 3L)));
        verify(payrollRepository, never()).save(any(Payroll.class));
    }

    private Attendance attendance(AttendanceStatus status, String overtimeHours) {
        Attendance attendance = new Attendance();
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(LocalDate.of(2026, 12, 7));
        attendance.setStatus(status);
        attendance.setOvertimeHours(new BigDecimal(overtimeHours));
        return attendance;
    }
}
