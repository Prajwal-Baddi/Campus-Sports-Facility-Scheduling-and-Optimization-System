package com.campus.scheduling.engine.dbms.query;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.campus.scheduling.engine.dbms.entity.AuditLog;

import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic filters for audit-log searches.
 */
public final class AuditLogSpecifications {

    private AuditLogSpecifications() {
    }

    public static Specification<AuditLog> matching(AuditLogSearchCriteria criteria) {
        AuditLogSearchCriteria c = criteria == null ? AuditLogSearchCriteria.empty() : criteria;
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (c.actorId() != null) {
                predicates.add(cb.equal(root.get("actor").get("id"), c.actorId()));
            }
            if (c.action() != null) {
                predicates.add(cb.equal(root.get("action"), c.action()));
            }
            if (c.entityType() != null && !c.entityType().isBlank()) {
                predicates.add(cb.equal(root.get("entityType"), c.entityType().trim().toUpperCase()));
            }
            if (c.entityId() != null) {
                predicates.add(cb.equal(root.get("entityId"), c.entityId()));
            }
            if (c.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), c.from()));
            }
            if (c.to() != null) {
                predicates.add(cb.lessThan(root.<Instant>get("occurredAt"), c.to()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}