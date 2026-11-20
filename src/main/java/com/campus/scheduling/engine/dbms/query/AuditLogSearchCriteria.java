
package com.campus.scheduling.engine.dbms.query;

import java.time.Instant;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.exception.InvalidRequestException;

/**
 * Optional audit-log filters. The time range is half-open: {@code from} inclusive, {@code to} exclusive.
 */
public record AuditLogSearchCriteria(
        Long actorId,
        AuditAction action,
        String entityType,
        Long entityId,
        Instant from,
        Instant to) {

    public AuditLogSearchCriteria {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidRequestException(
                    "The audit-log start time must not be after the end time.");
        }
    }

    public static AuditLogSearchCriteria empty() {
        return new AuditLogSearchCriteria(null, null, null, null, null, null);
    }
}
