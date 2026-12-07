package com.restaurant.backend.controller;

import com.restaurant.backend.entity.AuditLog;
import com.restaurant.backend.service.AuditLogService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/audit-logs")
@CrossOrigin(origins = "*")
public class AdminAuditController {

    private final AuditLogService auditLogService;

    public AdminAuditController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    public List<AuditLog> getAuditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(defaultValue = "100") int limit) {
        return auditLogService.recent(entityType, limit);
    }
}
