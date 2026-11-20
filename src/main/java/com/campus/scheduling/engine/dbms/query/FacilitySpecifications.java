package com.campus.scheduling.engine.dbms.query;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.campus.scheduling.engine.dbms.entity.Facility;

import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic filters for facility listings.
 */
public final class FacilitySpecifications {

    private FacilitySpecifications() {
    }

    public static Specification<Facility> matching(FacilitySearchCriteria criteria) {
        FacilitySearchCriteria c = criteria == null ? FacilitySearchCriteria.empty() : criteria;
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (c.sportType() != null) {
                predicates.add(cb.equal(root.get("sportType"), c.sportType()));
            }
            if (c.active() != null) {
                predicates.add(cb.equal(root.get("active"), c.active()));
            }
            if (c.minCapacity() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Integer>get("capacity"), c.minCapacity()));
            }
            if (c.nameContains() != null && !c.nameContains().isBlank()) {
                predicates.add(cb.like(cb.lower(root.<String>get("name")),
                        LikePatterns.contains(c.nameContains()), LikePatterns.ESCAPE));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}