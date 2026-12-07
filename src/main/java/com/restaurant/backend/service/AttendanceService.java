package com.restaurant.backend.service;

import com.restaurant.backend.dto.HrDtos.AttendanceRequest;
import com.restaurant.backend.dto.HrDtos.AttendanceResponse;
import com.restaurant.backend.dto.HrDtos.AttendanceSummary;
import com.restaurant.backend.entity.Attendance;
import com.restaurant.backend.entity.AttendanceStatus;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.EmployeeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Daily attendance. One record per employee and date; recording again updates
 * the existing row. Overtime is computed from worked hours above the configured
 * standard shift when it is not supplied explicitly.
 */
@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditLogService auditLogService;
    private final BigDecimal standardHours;

    public AttendanceService(AttendanceRepository attendanceRepository,
                             EmployeeRepository employeeRepository,
                             AuditLogService auditLogService,
                             @Value("${app.attendance.standard-hours:8}") BigDecimal standardHours) {
        if (standardHours == null || standardHours.signum() <= 0) {
            throw new IllegalArgumentException("Standard shift hours must be positive");
        }
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.auditLogService = auditLogService;
        this.standardHours = standardHours;
    }

    @Transactional
    public AttendanceResponse recordAttendance(AttendanceRequest request) {
        if (request == null || request.employeeId() == null) {
            throw new IllegalArgumentException("Employee ID is required");
        }
        LocalDate date = request.date() == null ? LocalDate.now() : request.date();
        AttendanceStatus status = parseStatus(request.status());
        if (request.checkIn() != null && request.checkOut() != null
                && !request.checkOut().isAfter(request.checkIn())) {
            throw new IllegalArgumentException("Check-out must be after check-in");
        }
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with id: " + request.employeeId()));

        Attendance attendance = attendanceRepository
                .findByEmployeeIdAndAttendanceDate(employee.getId(), date)
                .orElseGet(Attendance::new);
        boolean isNew = attendance.getId() == null;
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(date);
        attendance.setStatus(status);
        attendance.setCheckIn(request.checkIn());
        attendance.setCheckOut(request.checkOut());
        attendance.setNotes(trimToNull(request.notes()));

        BigDecimal overtime = request.overtimeHours();
        if (overtime == null) {
            overtime = attendance.workedHours().subtract(standardHours)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        if (overtime.signum() < 0) {
            throw new IllegalArgumentException("Overtime hours must be zero or positive");
        }
        attendance.setOvertimeHours(overtime);

        Attendance saved = attendanceRepository.save(attendance);
        auditLogService.record(isNew ? "CREATE" : "UPDATE", "ATTENDANCE", saved.getId(),
                employee.getEmployeeCode() + " " + date + " " + status);
        return mapAttendance(saved);
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> getAttendance(Long employeeId, String month) {
        MonthPeriod period = MonthPeriod.parse(month);
        List<Attendance> records = employeeId == null
                ? attendanceRepository.findByAttendanceDateBetweenOrderByAttendanceDateDesc(
                        period.from(), period.to())
                : attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        employeeId, period.from(), period.to());
        return records.stream().map(this::mapAttendance).toList();
    }

    @Transactional(readOnly = true)
    public AttendanceSummary getSummary(Long employeeId, String month) {
        if (employeeId == null) {
            throw new IllegalArgumentException("Employee ID is required");
        }
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with id: " + employeeId));
        MonthPeriod period = MonthPeriod.parse(month);
        List<Attendance> records = attendanceRepository
                .findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        employeeId, period.from(), period.to());
        int present = 0, absent = 0, leave = 0, halfDay = 0;
        BigDecimal overtime = BigDecimal.ZERO;
        BigDecimal worked = BigDecimal.ZERO;
        for (Attendance record : records) {
            switch (record.getStatus()) {
                case PRESENT -> present++;
                case ABSENT -> absent++;
                case LEAVE -> leave++;
                case HALF_DAY -> halfDay++;
            }
            overtime = overtime.add(record.getOvertimeHours());
            worked = worked.add(record.workedHours());
        }
        return new AttendanceSummary(employeeId, employee.getName(), period.label(),
                present, absent, leave, halfDay,
                overtime.setScale(2, RoundingMode.HALF_UP),
                worked.setScale(2, RoundingMode.HALF_UP));
    }

    private AttendanceStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return AttendanceStatus.PRESENT;
        }
        try {
            return AttendanceStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported attendance status: " + value);
        }
    }

    private AttendanceResponse mapAttendance(Attendance attendance) {
        return new AttendanceResponse(
                attendance.getId(),
                attendance.getEmployee().getId(),
                attendance.getEmployee().getName(),
                attendance.getAttendanceDate(),
                attendance.getStatus().name(),
                attendance.getCheckIn(),
                attendance.getCheckOut(),
                attendance.workedHours(),
                attendance.getOvertimeHours(),
                attendance.getNotes());
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
