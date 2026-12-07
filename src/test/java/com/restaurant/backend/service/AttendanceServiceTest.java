package com.restaurant.backend.service;

import com.restaurant.backend.dto.HrDtos.AttendanceRequest;
import com.restaurant.backend.dto.HrDtos.AttendanceResponse;
import com.restaurant.backend.dto.HrDtos.AttendanceSummary;
import com.restaurant.backend.entity.Attendance;
import com.restaurant.backend.entity.AttendanceStatus;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.repository.AttendanceRepository;
import com.restaurant.backend.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceServiceTest {

    private AttendanceRepository attendanceRepository;
    private EmployeeRepository employeeRepository;
    private AttendanceService attendanceService;
    private Employee employee;
    private final LocalDate date = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void setUp() {
        attendanceRepository = mock(AttendanceRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        attendanceService = new AttendanceService(
                attendanceRepository, employeeRepository, mock(AuditLogService.class),
                new BigDecimal("8"));
        employee = new Employee();
        employee.setId(3L);
        employee.setName("Asha");
        employee.setEmployeeCode("EMP-3");
        when(employeeRepository.findById(3L)).thenReturn(Optional.of(employee));
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(invocation -> {
            Attendance attendance = invocation.getArgument(0);
            if (attendance.getId() == null) attendance.setId(7L);
            return attendance;
        });
    }

    @Test
    void computesOvertimeFromWorkedHoursAboveStandardShift() {
        when(attendanceRepository.findByEmployeeIdAndAttendanceDate(3L, date))
                .thenReturn(Optional.empty());

        AttendanceResponse response = attendanceService.recordAttendance(new AttendanceRequest(
                3L, date, "PRESENT", LocalTime.of(9, 0), LocalTime.of(19, 0), null, null));

        assertEquals(new BigDecimal("10.00"), response.workedHours());
        assertEquals(0, new BigDecimal("2.00").compareTo(response.overtimeHours()));
    }

    @Test
    void recordingTheSameDayUpdatesTheExistingRow() {
        Attendance existing = new Attendance();
        existing.setId(5L);
        existing.setEmployee(employee);
        existing.setAttendanceDate(date);
        when(attendanceRepository.findByEmployeeIdAndAttendanceDate(3L, date))
                .thenReturn(Optional.of(existing));

        AttendanceResponse response = attendanceService.recordAttendance(new AttendanceRequest(
                3L, date, "ABSENT", null, null, BigDecimal.ZERO, "Sick"));

        assertEquals(5L, response.id());
        assertEquals("ABSENT", response.status());
        assertEquals(0, BigDecimal.ZERO.compareTo(response.overtimeHours()));
    }

    @Test
    void rejectsCheckOutBeforeCheckIn() {
        assertThrows(IllegalArgumentException.class, () -> attendanceService.recordAttendance(
                new AttendanceRequest(3L, date, "PRESENT",
                        LocalTime.of(10, 0), LocalTime.of(9, 0), null, null)));
        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void summaryCountsStatusesAndTotals() {
        when(employeeRepository.findById(3L)).thenReturn(Optional.of(employee));
        when(attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                3L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(
                        record(AttendanceStatus.PRESENT, "8.00", "1.00"),
                        record(AttendanceStatus.ABSENT, "0.00", "0.00"),
                        record(AttendanceStatus.LEAVE, "0.00", "0.00")));

        AttendanceSummary summary = attendanceService.getSummary(3L, "2026-12");

        assertEquals(1, summary.presentDays());
        assertEquals(1, summary.absentDays());
        assertEquals(1, summary.leaveDays());
        assertEquals(0, new BigDecimal("1.00").compareTo(summary.overtimeHours()));
    }

    private Attendance record(AttendanceStatus status, String workedHours, String overtime) {
        Attendance attendance = new Attendance();
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(date);
        attendance.setStatus(status);
        if (status == AttendanceStatus.PRESENT) {
            attendance.setCheckIn(LocalTime.of(9, 0));
            attendance.setCheckOut(LocalTime.of(17, 0));
        }
        attendance.setOvertimeHours(new BigDecimal(overtime));
        return attendance;
    }
}
