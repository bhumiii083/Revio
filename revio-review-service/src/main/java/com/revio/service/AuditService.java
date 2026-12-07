package com.revio.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.revio.common.web.PageResponse;
import com.revio.dto.AuditDtos.AuditLogResponse;
import com.revio.entity.AuditLog;
import com.revio.repo.AuditLogRepository;

/**
 * Audit entries are written only by the services themselves (there is deliberately no public
 * "write a log" endpoint, which anyone could have used to forge history).
 */
@Service
public class AuditService {

    private final AuditLogRepository repo;

    public AuditService(AuditLogRepository repo) {
        this.repo = repo;
    }

    public void record(String action, String performedBy, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setAction(action);
        log.setPerformedBy(performedBy);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details != null && details.length() > 1000 ? details.substring(0, 1000) : details);
        repo.save(log);
    }

    public PageResponse<AuditLogResponse> page(int page, int size) {
        Page<AuditLog> p = repo.findAll(PageRequest.of(Math.max(0, page), clamp(size), Sort.by("id").descending()));
        return PageResponse.of(p.getContent().stream().map(AuditLogResponse::from).toList(), p.getNumber(),
                p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    static int clamp(int size) {
        return Math.max(1, Math.min(100, size));
    }
}
