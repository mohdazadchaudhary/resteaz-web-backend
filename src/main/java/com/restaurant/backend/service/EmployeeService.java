package com.restaurant.backend.service;

import com.restaurant.backend.dto.HrDtos.EmployeeRequest;
import com.restaurant.backend.dto.HrDtos.EmployeeResponse;
import com.restaurant.backend.dto.HrDtos.EmployeeStatusRequest;
import com.restaurant.backend.entity.Employee;
import com.restaurant.backend.entity.EmployeeStatus;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.repository.EmployeeRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Employee master data.
 */
@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final RestaurantRepository restaurantRepository;
    private final AuditLogService auditLogService;

    public EmployeeService(EmployeeRepository employeeRepository,
                           RestaurantRepository restaurantRepository,
                           AuditLogService auditLogService) {
        this.employeeRepository = employeeRepository;
        this.restaurantRepository = restaurantRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getEmployees() {
        return employeeRepository.findAllByOrderByNameAsc().stream().map(this::mapEmployee).toList();
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployee(Long id) {
        return mapEmployee(findEmployee(id));
    }

    @Transactional
    public EmployeeResponse createEmployee(EmployeeRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Employee request is required");
        }
        String code = requireCode(request.employeeCode());
        if (employeeRepository.findByEmployeeCode(code).isPresent()) {
            throw new IllegalStateException("Employee code already exists: " + code);
        }
        Employee employee = new Employee();
        applyEmployeeRequest(employee, request, code);
        Employee saved = employeeRepository.save(employee);
        auditLogService.record("CREATE", "EMPLOYEE", saved.getId(), saved.getEmployeeCode());
        return mapEmployee(saved);
    }

    @Transactional
    public EmployeeResponse updateEmployee(Long id, EmployeeRequest request) {
        Employee employee = findEmployee(id);
        if (request == null) {
            throw new IllegalArgumentException("Employee request is required");
        }
        String code = requireCode(request.employeeCode());
        employeeRepository.findByEmployeeCode(code).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new IllegalStateException("Employee code already exists: " + code);
            }
        });
        applyEmployeeRequest(employee, request, code);
        Employee saved = employeeRepository.save(employee);
        auditLogService.record("UPDATE", "EMPLOYEE", saved.getId(), saved.getEmployeeCode());
        return mapEmployee(saved);
    }

    @Transactional
    public EmployeeResponse updateStatus(Long id, EmployeeStatusRequest request) {
        Employee employee = findEmployee(id);
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw new IllegalArgumentException("Employee status is required");
        }
        EmployeeStatus status;
        try {
            status = EmployeeStatus.valueOf(request.status().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported employee status: " + request.status());
        }
        employee.setStatus(status);
        Employee saved = employeeRepository.save(employee);
        auditLogService.record("STATUS_" + status.name(), "EMPLOYEE", saved.getId(), saved.getEmployeeCode());
        return mapEmployee(saved);
    }

    private Employee findEmployee(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Employee ID is required");
        }
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
    }

    private String requireCode(String value) {
        String code = trimToNull(value);
        if (code == null) {
            throw new IllegalArgumentException("Employee code is required");
        }
        if (code.length() > 40) {
            throw new IllegalArgumentException("Employee code must be at most 40 characters");
        }
        return code;
    }

    private void applyEmployeeRequest(Employee employee, EmployeeRequest request, String code) {
        String name = trimToNull(request.name());
        if (name == null) {
            throw new IllegalArgumentException("Employee name is required");
        }
        BigDecimal salary = request.monthlySalary() == null
                ? BigDecimal.ZERO
                : request.monthlySalary();
        if (salary.signum() < 0) {
            throw new IllegalArgumentException("Monthly salary must be zero or positive");
        }
        employee.setEmployeeCode(code);
        employee.setName(name);
        employee.setPhone(trimToNull(request.phone()));
        employee.setEmail(trimToNull(request.email()));
        employee.setDesignation(trimToNull(request.designation()));
        employee.setDepartment(trimToNull(request.department()));
        employee.setJoiningDate(request.joiningDate());
        employee.setMonthlySalary(salary);
        employee.setEmergencyContact(trimToNull(request.emergencyContact()));
        if (request.branchId() == null) {
            employee.setBranch(null);
        } else {
            Restaurant branch = restaurantRepository.findById(request.branchId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Restaurant not found with id: " + request.branchId()));
            employee.setBranch(branch);
        }
    }

    private EmployeeResponse mapEmployee(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getName(),
                employee.getPhone(),
                employee.getEmail(),
                employee.getDesignation(),
                employee.getDepartment(),
                employee.getJoiningDate(),
                employee.getStatus().name(),
                employee.getMonthlySalary(),
                employee.getBranch() == null ? null : employee.getBranch().getId(),
                employee.getBranch() == null ? null : employee.getBranch().getName(),
                employee.getEmergencyContact());
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
