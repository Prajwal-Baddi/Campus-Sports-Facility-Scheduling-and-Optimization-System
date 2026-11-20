package com.campus.scheduling.engine.daa.dto;

import java.util.List;

import com.campus.scheduling.engine.daa.model.AllocationDecision;

/**
 * Result of {@code POST /api/v1/scheduling/alternatives}. Advisory only: a slot shown here can
 * still be taken before the user books it; the booking workflow re-checks under a lock.
 *
 * @param requestedSlotAvailable true if the requested slot is free as-is (no override needed)
 * @param requestedDecision      the allocation decision for the requested slot
 * @param alternatives           ranked alternatives, best first; may be empty
 */
public record AlternativesResult(
        boolean requestedSlotAvailable,
        AllocationDecision requestedDecision,
        List<AlternativeOption> alternatives) {

    public AlternativesResult {
        alternatives = List.copyOf(alternatives);
    }
}