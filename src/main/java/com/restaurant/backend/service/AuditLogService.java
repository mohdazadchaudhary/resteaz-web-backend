package com.restaurant.backend.service;

import com.restaurant.backend.entity.AuditLog;
import com.restaurant.backend.repository.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Writes and reads the administrative audit trail.
 */
@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public AuditLog record(String action, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setActor(currentActor());
        log.setDetails(details);
        return auditLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> recent(String entityType, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 500);
        PageRequest page = PageRequest.of(0, safeLimit);
        return entityType == null || entityType.isBlank()
                ? auditLogRepository.findAllByOrderByCreatedAtDesc(page)
                : auditLogRepository.findByEntityTypeOrderByCreatedAtDesc(entityType, page);
    }

    private String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "SYSTEM";
        }
        String name = authentication.getName();
        return name == null || "anonymousUser".equals(name) ? "SYSTEM" : name;
    }
}
