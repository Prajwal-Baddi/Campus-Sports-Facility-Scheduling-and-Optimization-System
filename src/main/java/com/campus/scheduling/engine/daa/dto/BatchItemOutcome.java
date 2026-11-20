package com.campus.scheduling.engine.daa.dto;

import java.util.List;

import com.campus.scheduling.engine.daa.model.RejectionReason;

/**
 * Outcome for one request of a batch plan.
 *
 * @param index            zero-based position of the request in the submitted list
 * @param allocated        true if the optimizer allocated the request
 * @param priorityWeight   priority weight used (0 for invalid requests)
 * @param policyReference  policy reference the booking would carry; {@code null} when not allocated
 * @param rejectionReasons reasons when not allocated
 */
public record BatchItemOutcome(
        int index,
        boolean allocated,
        int priorityWeight,
        String policyReference,
        List<RejectionReason> rejectionReasons) {

    public BatchItemOutcome {
        rejectionReasons = List.copyOf(rejectionReasons);
    }
}