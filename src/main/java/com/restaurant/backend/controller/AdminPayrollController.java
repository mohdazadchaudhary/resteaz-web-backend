package com.restaurant.backend.controller;

import com.restaurant.backend.dto.HrDtos.AdvanceRequest;
import com.restaurant.backend.dto.HrDtos.AdvanceResponse;
import com.restaurant.backend.dto.HrDtos.HrOverviewResponse;
import com.restaurant.backend.dto.HrDtos.PayrollGenerateRequest;
import com.restaurant.backend.dto.HrDtos.PayrollResponse;
import com.restaurant.backend.dto.HrDtos.PayrollSummary;
import com.restaurant.backend.service.PayrollService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/payroll")
@CrossOrigin(origins = "*")
public class AdminPayrollController {

    private final PayrollService payrollService;

    public AdminPayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @GetMapping
    public List<PayrollResponse> getPayroll(@RequestParam(required = false) String month) {
        return payrollService.getPayroll(month);
    }

    @GetMapping("/{id}")
    public PayrollResponse getPayrollEntry(@PathVariable Long id) {
        return payrollService.getPayroll(id);
    }

    @GetMapping("/summary")
    public PayrollSummary getSummary(@RequestParam(required = false) String month) {
        return payrollService.getSummary(month);
    }

    @GetMapping("/overview")
    public HrOverviewResponse getOverview() {
        return payrollService.getOverview();
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public List<PayrollResponse> generatePayroll(@RequestBody(required = false) PayrollGenerateRequest request) {
        return payrollService.generatePayroll(request);
    }

    @PostMapping("/{id}/pay")
    public PayrollResponse markPaid(@PathVariable Long id) {
        return payrollService.markPaid(id);
    }

    @GetMapping("/advances")
    public List<AdvanceResponse> getAdvances(@RequestParam(required = false) Long employeeId) {
        return payrollService.getAdvances(employeeId);
    }

    @PostMapping("/advances")
    @ResponseStatus(HttpStatus.CREATED)
    public AdvanceResponse recordAdvance(@RequestBody AdvanceRequest request) {
        return payrollService.recordAdvance(request);
    }
}
