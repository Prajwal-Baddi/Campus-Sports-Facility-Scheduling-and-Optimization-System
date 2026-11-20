package com.campus.scheduling.engine.dbms.query;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.campus.scheduling.engine.dbms.entity.Booking;

import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic filters for booking searches (user history and administrative search).
 */
public final class BookingSpecifications {

    private BookingSpecifications() {
    }

    public static Specification<Booking> matching(BookingSearchCriteria criteria) {
        BookingSearchCriteria c = criteria == null ? BookingSearchCriteria.empty() : criteria;
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (c.userId() != null) {
                predicates.add(cb.equal(root.get("user").get("id"), c.userId()));
            }
            if (c.facilityId() != null) {
                predicates.add(cb.equal(root.get("facility").get("id"), c.facilityId()));
            }
            if (c.sportType() != null) {
                predicates.add(cb.equal(root.get("facility").get("sportType"), c.sportType()));
            }
            if (c.status() != null) {
                predicates.add(cb.equal(root.get("status"), c.status()));
            }
            if (c.category() != null) {
                predicates.add(cb.equal(root.get("category"), c.category()));
            }
            if (c.fromDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("bookingDate"), c.fromDate()));
            }
            if (c.toDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<LocalDate>get("bookingDate"), c.toDate()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}