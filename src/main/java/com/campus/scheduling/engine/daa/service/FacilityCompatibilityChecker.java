package com.campus.scheduling.engine.daa.service;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.campus.scheduling.engine.dbms.entity.Facility;

/**
 * Facility suitability rules: capacity and, for alternatives, active status and same sport.
 */
@Component
public class FacilityCompatibilityChecker {

    public boolean hasCapacityFor(Facility facility, int participants) {
        return facility.canHost(participants);
    }

    /**
     * @return true if {@code candidate} is an active facility of the same sport as {@code requested},
     *         different from it, with enough capacity
     */
    public boolean isCompatibleAlternative(Facility requested, Facility candidate, int participants) {
        return candidate.isActive()
                && candidate.getSportType() == requested.getSportType()
                && !candidate.getId().equals(requested.getId())
                && candidate.canHost(participants);
    }

    /**
     * Keeps compatible candidates in their given order, up to {@code limit}.
     */
    public List<Facility> selectCompatible(Facility requested, Collection<Facility> candidates,
                                           int participants, int limit) {
        return candidates.stream()
                .filter(candidate -> isCompatibleAlternative(requested, candidate, participants))
                .limit(Math.max(limit, 0))
                .toList();
    }
}