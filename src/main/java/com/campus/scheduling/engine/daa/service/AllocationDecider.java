package com.campus.scheduling.engine.daa.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.DisplacementCandidate;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;

/**
 * Allocation decision logic.
 *
 * <ol>
 *   <li>Hard problems (category not permitted, capacity exceeded, facility inactive, outside hours,
 *       maintenance) reject the request; no override can fix them.</li>
 *   <li>A free slot is allocated.</li>
 *   <li>A contested slot is rejected unless an override was requested and every override rule in
 *       {@link PriorityPolicy#checkOverride} is satisfied.</li>
 * </ol>
 */
@Service
public class AllocationDecider {

    private final PriorityPolicy priorityPolicy;
    private final FacilityCompatibilityChecker compatibilityChecker;

    public AllocationDecider(PriorityPolicy priorityPolicy, FacilityCompatibilityChecker compatibilityChecker) {
        this.priorityPolicy = priorityPolicy;
        this.compatibilityChecker = compatibilityChecker;
    }

    /**
     * @param inspection state of the requested slot (ideally taken under the facility lock)
     */
    public AllocationDecision decide(SchedulingRequest request, Facility facility, SlotInspection inspection) {
        int weight = priorityPolicy.weightOf(request.category());
        List<RejectionReason> hard = new ArrayList<>();

        if (!priorityPolicy.isCategoryAllowed(request.requesterRole(), request.category())) {
            hard.add(RejectionReason.of(RejectionCode.CATEGORY_NOT_PERMITTED));
        }
        if (!compatibilityChecker.hasCapacityFor(facility, request.participantCount())) {
            hard.add(RejectionReason.of(RejectionCode.CAPACITY_EXCEEDED,
                    "The facility holds at most " + facility.getCapacity() + " participants."));
        }
        if (!inspection.facilityActive()) {
            hard.add(RejectionReason.of(RejectionCode.FACILITY_INACTIVE));
        }
        if (!inspection.withinOperatingHours()) {
            hard.add(RejectionReason.of(RejectionCode.OUTSIDE_OPERATING_HOURS));
        }
        if (!inspection.maintenanceOverlaps().isEmpty()) {
            hard.add(RejectionReason.of(RejectionCode.UNDER_MAINTENANCE));
        }

        if (!hard.isEmpty()) {
            if (inspection.hasConflicts()) {
                hard.add(RejectionReason.of(RejectionCode.SLOT_OCCUPIED));
            }
            return AllocationDecision.reject(weight, hard);
        }

        if (!inspection.hasConflicts()) {
            return AllocationDecision.allocate(weight,
                    priorityPolicy.policyReference(request.category(), false));
        }

        if (!request.overrideRequested()) {
            return AllocationDecision.reject(weight, List.of(RejectionReason.of(RejectionCode.SLOT_OCCUPIED)));
        }

        List<DisplacementCandidate> candidates = inspection.conflicts().stream()
                .map(DisplacementCandidate::from)
                .toList();
        List<RejectionReason> overrideProblems = priorityPolicy.checkOverride(request, candidates);
        if (!overrideProblems.isEmpty()) {
            List<RejectionReason> reasons = new ArrayList<>();
            reasons.add(RejectionReason.of(RejectionCode.SLOT_OCCUPIED));
            reasons.addAll(overrideProblems);
            return AllocationDecision.reject(weight, reasons);
        }

        List<Long> displacedIds = candidates.stream().map(DisplacementCandidate::bookingId).toList();
        return AllocationDecision.allocateWithOverride(weight,
                priorityPolicy.policyReference(request.category(), true), displacedIds);
    }
}