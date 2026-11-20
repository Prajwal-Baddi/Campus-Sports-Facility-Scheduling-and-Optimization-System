package com.campus.scheduling.engine.daa.model;

import java.util.List;

/**
 * Result of the allocation decision (E2 modules 6 and 7).
 *
 * @param outcome             what should happen to the request
 * @param requestWeight       priority weight of the request's category
 * @param policyReference     value to store in {@code Booking.policyReference}; {@code null} when rejected
 * @param displacedBookingIds bookings to displace; non-empty only for {@code ALLOCATE_WITH_OVERRIDE}
 * @param rejectionReasons    why the request was rejected; non-empty only for {@code REJECT}
 */
public record AllocationDecision(
        Outcome outcome,
        int requestWeight,
        String policyReference,
        List<Long> displacedBookingIds,
        List<RejectionReason> rejectionReasons) {

    public enum Outcome {
        /** The slot is free; book it. */
        ALLOCATE,
        /** The slot is taken by lower-priority bookings that an authorized override may displace. */
        ALLOCATE_WITH_OVERRIDE,
        /** The request cannot be allocated. */
        REJECT
    }

    public AllocationDecision {
        displacedBookingIds = List.copyOf(displacedBookingIds);
        rejectionReasons = List.copyOf(rejectionReasons);
    }

    public static AllocationDecision allocate(int weight, String policyReference) {
        return new AllocationDecision(Outcome.ALLOCATE, weight, policyReference, List.of(), List.of());
    }

    public static AllocationDecision allocateWithOverride(int weight, String policyReference,
                                                          List<Long> displacedBookingIds) {
        return new AllocationDecision(Outcome.ALLOCATE_WITH_OVERRIDE, weight, policyReference,
                displacedBookingIds, List.of());
    }

    public static AllocationDecision reject(int weight, List<RejectionReason> reasons) {
        return new AllocationDecision(Outcome.REJECT, weight, null, List.of(), reasons);
    }

    public boolean isAllocated() {
        return outcome != Outcome.REJECT;
    }

    public boolean requiresOverride() {
        return outcome == Outcome.ALLOCATE_WITH_OVERRIDE;
    }
}