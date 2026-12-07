package com.revio.dto;

import java.time.LocalDateTime;

import com.revio.entity.AuditLog;

public final class AuditDtos {

    private AuditDtos() {}

    public record AuditLogResponse(Long id, String action, String performedBy, LocalDateTime timestamp,
            String entityType, Long entityId, String details) {

        public static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(a.getId(), a.getAction(), a.getPerformedBy(), a.getTimestamp(),
                    a.getEntityType(), a.getEntityId(), a.getDetails());
        }
    }
}
