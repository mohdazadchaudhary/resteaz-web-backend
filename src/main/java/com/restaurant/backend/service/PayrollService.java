package com.restaurant.backend.service;

import com.restaurant.backend.dto.HrDtos.AdvanceRequest;
import com.restaurant.backend.dto.HrDtos.AdvanceResponse;
import com.restaurant.backend.dto.HrDtos.HrOverviewResponse;
import com.restaurant.backend.dto.HrDtos.PayrollGenerateRequest;
import com.restaurant.backend.dto.HrDtos.PayrollResponse;
import com.restaurant.backend.dto.HrDtos.PayrollSummary;
import com.restaurant.backend.entity.Attendance;
import com.restaurant.backend.entity.AttendanceStatus;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.entity.EmployeeStatus;
import com.restaurant.backend.entity.Payroll;
import com.restaurant.backend.entity.PayrollStatus;
import com.restaurant.backend.entity.SalaryAdvance;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.EmployeeRepository;
import com.restaurant.backend.repository.PayrollRepository;
import com.restaurant.backend.repository.SalaryAdvanceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Monthly payroll generation and salary advances.
 *
 * <p>Money rules are configuration-driven. Allowances, overtime pay and
 * absence deductions are all zero unless configured, so the system never
 * invents deductions. Outstanding advances are recovered in FIFO order and only
 * when the full advance fits within the payable amount.</p>
 */
@Service
public class PayrollService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PayrollRepository payrollRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final SalaryAdvanceRepository advanceRepository;
    private final AuditLogService auditLogService;
    private final BigDecimal allowancePercent;
    private final BigDecimal overtimeHourlyRate;
    private final BigDecimal absenceDeductionPerDay;

    public PayrollService(PayrollRepository payrollRepository,
                          EmployeeRepository employeeRepository,
                          AttendanceRepository attendanceRepository,
                          SalaryAdvanceRepository advanceRepository,
                          AuditLogService auditLogService,
                          @Value("${app.payroll.allowance-percent:0}") BigDecimal allowancePercent,
                          @Value("${app.payroll.overtime-hourly-rate:0}") BigDecimal overtimeHourlyRate,
                          @Value("${app.payroll.absence-deduction-per-day:0}") BigDecimal absenceDeductionPerDay) {
        requireNonNegative(allowancePercent, "allowance percent");
        requireNonNegative(overtimeHourlyRate, "overtime hourly rate");
        requireNonNegative(absenceDeductionPerDay, "absence deduction per day");
        this.payrollRepository = payrollRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.advanceRepository = advanceRepository;
        this.auditLogService = auditLogService;
        this.allowancePercent = allowancePercent;
        this.overtimeHourlyRate = overtimeHourlyRate;
        this.absenceDeductionPerDay = absenceDeductionPerDay;
    }

    @Transactional
    public List<PayrollResponse> generatePayroll(PayrollGenerateRequest request) {
        MonthPeriod period = MonthPeriod.parse(request == null ? null : request.month());
        List<Employee> employees;
        if (request != null && request.employeeId() != null) {
            employees = List.of(findEmployee(request.employeeId()));
        } else {
            employees = employeeRepository.findByStatusOrderByNameAsc(EmployeeStatus.ACTIVE);
        }
        if (employees.isEmpty()) {
            throw new IllegalStateException("No active employees to run payroll for");
        }
        List<PayrollResponse> generated = new ArrayList<>();
        for (Employee employee : employees) {
            generated.add(generateFor(employee, period));
        }
        return generated;
    }

    @Transactional(readOnly = true)
    public List<PayrollResponse> getPayroll(String month) {
        List<Payroll> payrolls = month == null || month.isBlank()
                ? payrollRepository.findAllWithEmployee()
                : payrollRepository.findByPayrollMonthWithEmployee(MonthPeriod.parse(month).label());
        return payrolls.stream().map(this::mapPayroll).toList();
    }

    @Transactional(readOnly = true)
    public PayrollResponse getPayroll(Long id) {
        return mapPayroll(findPayroll(id));
    }

    @Transactional
    public PayrollResponse markPaid(Long id) {
        Payroll payroll = findPayroll(id);
        if (payroll.getStatus() == PayrollStatus.PAID) {
            return mapPayroll(payroll);
        }
        payroll.setStatus(PayrollStatus.PAID);
        payroll.setPaidAt(LocalDateTime.now());
        Payroll saved = payrollRepository.save(payroll);
        auditLogService.record("PAY", "PAYROLL", saved.getId(),
                saved.getEmployee().getEmployeeCode() + " " + saved.getPayrollMonth());
        return mapPayroll(saved);
    }

    @Transactional(readOnly = true)
    public PayrollSummary getSummary(String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        List<Payroll> payrolls = payrollRepository.findByPayrollMonthWithEmployee(period.label());
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        for (Payroll payroll : payrolls) {
            gross = gross.add(payroll.getBasicSalary())
                    .add(payroll.getAllowances())
                    .add(payroll.getOvertimeAmount());
            net = net.add(payroll.getNetSalary());
            if (payroll.getStatus() == PayrollStatus.PAID) {
                paid = paid.add(payroll.getNetSalary());
            } else {
                pending = pending.add(payroll.getNetSalary());
            }
        }
        return new PayrollSummary(period.label(), payrolls.size(),
                gross.setScale(2, RoundingMode.HALF_UP),
                net.setScale(2, RoundingMode.HALF_UP),
                pending.setScale(2, RoundingMode.HALF_UP),
                paid.setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional(readOnly = true)
    public HrOverviewResponse getOverview() {
        LocalDate today = LocalDate.now();
        String month = YearMonth.from(today).toString();
        List<Payroll> payrolls = payrollRepository.findByPayrollMonthWithEmployee(month);
        BigDecimal monthlyPayrollTotal = payrolls.stream()
                .map(Payroll::getNetSalary).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendingPayrollTotal = payrolls.stream()
                .filter(payroll -> payroll.getStatus() == PayrollStatus.PENDING)
                .map(Payroll::getNetSalary).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Attendance> todayAttendance = attendanceRepository
                .findByAttendanceDateBetweenOrderByAttendanceDateDesc(today, today);
        int absentToday = (int) todayAttendance.stream()
                .filter(attendance -> attendance.getStatus() == AttendanceStatus.ABSENT)
                .count();
        BigDecimal outstandingAdvances = advanceRepository.findByRecoveredFalse().stream()
                .map(SalaryAdvance::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<PayrollResponse> recentPayroll = payrollRepository.findAllWithEmployee().stream()
                .limit(5).map(this::mapPayroll).toList();
        return new HrOverviewResponse(
                employeeRepository.findByStatusOrderByNameAsc(EmployeeStatus.ACTIVE).size(),
                employeeRepository.count(),
                monthlyPayrollTotal.setScale(2, RoundingMode.HALF_UP),
                pendingPayrollTotal.setScale(2, RoundingMode.HALF_UP),
                todayAttendance.size(),
                absentToday,
                outstandingAdvances.setScale(2, RoundingMode.HALF_UP),
                recentPayroll);
    }

    @Transactional
    public AdvanceResponse recordAdvance(AdvanceRequest request) {
        if (request == null || request.employeeId() == null) {
            throw new IllegalArgumentException("Employee ID is required");
        }
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("Advance amount must be positive");
        }
        Employee employee = findEmployee(request.employeeId());
        SalaryAdvance advance = new SalaryAdvance();
        advance.setEmployee(employee);
        advance.setAmount(request.amount());
        advance.setAdvanceDate(request.advanceDate() == null ? LocalDate.now() : request.advanceDate());
        advance.setNote(trimToNull(request.note()));
        SalaryAdvance saved = advanceRepository.save(advance);
        auditLogService.record("ADVANCE", "EMPLOYEE", employee.getId(),
                request.amount().toPlainString());
        return mapAdvance(saved);
    }

    @Transactional(readOnly = true)
    public List<AdvanceResponse> getAdvances(Long employeeId) {
        List<SalaryAdvance> advances = employeeId == null
                ? advanceRepository.findAllByOrderByAdvanceDateDesc()
                : advanceRepository.findByEmployeeIdOrderByAdvanceDateDesc(employeeId);
        return advances.stream().map(this::mapAdvance).toList();
    }

    private PayrollResponse generateFor(Employee employee, MonthPeriod period) {
        if (payrollRepository.existsByEmployeeIdAndPayrollMonth(employee.getId(), period.label())) {
            throw new IllegalStateException(
                    "Payroll already generated for " + employee.getName() + " in " + period.label());
        }
        List<Attendance> attendance = attendanceRepository
                .findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        employee.getId(), period.from(), period.to());
        long absentDays = attendance.stream()
                .filter(record -> record.getStatus() == AttendanceStatus.ABSENT)
                .count();
        BigDecimal overtimeHours = attendance.stream()
                .map(Attendance::getOvertimeHours)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal basic = employee.getMonthlySalary() == null
                ? BigDecimal.ZERO : employee.getMonthlySalary();
        BigDecimal allowances = basic.multiply(allowancePercent)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal overtimeAmount = overtimeHours.multiply(overtimeHourlyRate)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal deductions = absenceDeductionPerDay.multiply(BigDecimal.valueOf(absentDays))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal gross = basic.add(allowances).add(overtimeAmount)
                .subtract(deductions).max(BigDecimal.ZERO);

        List<SalaryAdvance> advances = advanceRepository.findByEmployeeIdAndRecoveredFalse(employee.getId());
        BigDecimal advanceDeduction = BigDecimal.ZERO;
        List<SalaryAdvance> advancesToRecover = new ArrayList<>();
        for (SalaryAdvance advance : advances) {
            BigDecimal candidate = advanceDeduction.add(advance.getAmount());
            if (candidate.compareTo(gross) <= 0) {
                advanceDeduction = candidate;
                advancesToRecover.add(advance);
            }
        }

        Payroll payroll = new Payroll();
        payroll.setEmployee(employee);
        payroll.setPayrollMonth(period.label());
        payroll.setBasicSalary(basic);
        payroll.setAllowances(allowances);
        payroll.setOvertimeAmount(overtimeAmount);
        payroll.setDeductions(deductions);
        payroll.setAdvanceDeduction(advanceDeduction);
        payroll.setNetSalary(gross.subtract(advanceDeduction).setScale(2, RoundingMode.HALF_UP));
        payroll.setStatus(PayrollStatus.PENDING);
        payroll.setGeneratedAt(LocalDateTime.now());
        Payroll saved = payrollRepository.save(payroll);

        for (SalaryAdvance advance : advancesToRecover) {
            advance.setRecovered(true);
            advance.setPayrollId(saved.getId());
            advanceRepository.save(advance);
        }
        auditLogService.record("GENERATE", "PAYROLL", saved.getId(),
                employee.getEmployeeCode() + " " + period.label());
        return mapPayroll(saved);
    }

    private Employee findEmployee(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
    }

    private Payroll findPayroll(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Payroll ID is required");
        }
        return payrollRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll not found with id: " + id));
    }

    private PayrollResponse mapPayroll(Payroll payroll) {
        return new PayrollResponse(
                payroll.getId(),
                payroll.getEmployee().getId(),
                payroll.getEmployee().getName(),
                payroll.getPayrollMonth(),
                payroll.getBasicSalary(),
                payroll.getAllowances(),
                payroll.getOvertimeAmount(),
                payroll.getDeductions(),
                payroll.getAdvanceDeduction(),
                payroll.getNetSalary(),
                payroll.getStatus().name(),
                payroll.getGeneratedAt(),
                payroll.getPaidAt());
    }

    private AdvanceResponse mapAdvance(SalaryAdvance advance) {
        return new AdvanceResponse(
                advance.getId(),
                advance.getEmployee().getId(),
                advance.getEmployee().getName(),
                advance.getAmount(),
                advance.getAdvanceDate(),
                advance.getNote(),
                advance.isRecovered(),
                advance.getPayrollId());
    }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Payroll " + label + " must be zero or positive");
        }
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
