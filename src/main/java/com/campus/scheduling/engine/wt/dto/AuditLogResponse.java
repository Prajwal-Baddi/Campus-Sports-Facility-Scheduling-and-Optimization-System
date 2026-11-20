package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.engine.dbms.entity.AuditLog;

/**
 * Audit entry as returned to system administrators. {@code actorId} and {@code actorName} are
 * {@code null} for system-initiated actions.
 */
public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorName,
        AuditAction action,
        String entityType,
        Long entityId,
        String reason,
        String metadata,
        Instant occurredAt) {

    /**
     * Must be called while the persistence context is open.
     */
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActor() == null ? null : log.getActor().getId(),
                log.getActor() == null ? null : log.getActor().getName(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getReason(),
                log.getMetadata(),
                log.getOccurredAt());
    }
}