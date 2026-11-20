package com.campus.scheduling.engine.daa.dto;

import java.util.List;

/**
 * Result of {@code POST /api/v1/scheduling/optimize}. This is a plan: nothing is booked or changed.
 *
 * @param outcomes        one entry per submitted request, in submission order
 * @param allocatedCount  number of requests the plan allocates
 * @param rejectedCount   number of requests the plan rejects
 * @param allocatedWeight sum of the priority weights of the allocated requests
 */
public record BatchAllocationResult(
        List<BatchItemOutcome> outcomes,
        int allocatedCount,
        int rejectedCount,
        long allocatedWeight) {

    public BatchAllocationResult {
        outcomes = List.copyOf(outcomes);
    }
}