package com.restaurant.backend.controller;

import com.restaurant.backend.dto.HrDtos.AttendanceRequest;
import com.restaurant.backend.dto.HrDtos.AttendanceResponse;
import com.restaurant.backend.dto.HrDtos.AttendanceSummary;
import com.restaurant.backend.service.AttendanceService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/attendance")
@CrossOrigin(origins = "*")
public class AdminAttendanceController {

    private final AttendanceService attendanceService;

    public AdminAttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping
    public List<AttendanceResponse> getAttendance(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String month) {
        return attendanceService.getAttendance(employeeId, month);
    }

    @PostMapping
    public AttendanceResponse recordAttendance(@RequestBody AttendanceRequest request) {
        return attendanceService.recordAttendance(request);
    }

    @GetMapping("/summary")
    public AttendanceSummary getSummary(@RequestParam Long employeeId,
                                        @RequestParam(required = false) String month) {
        return attendanceService.getSummary(employeeId, month);
    }
}
