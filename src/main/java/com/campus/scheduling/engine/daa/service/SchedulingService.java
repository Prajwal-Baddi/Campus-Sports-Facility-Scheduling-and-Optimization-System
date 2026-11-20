package com.campus.scheduling.engine.daa.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.daa.algorithm.BatchAllocationOptimizer;
import com.campus.scheduling.engine.daa.algorithm.BlockedIntervals;
import com.campus.scheduling.engine.daa.algorithm.IntervalConflictDetector;
import com.campus.scheduling.engine.daa.dto.AlternativesResult;
import com.campus.scheduling.engine.daa.dto.BatchAllocationResult;
import com.campus.scheduling.engine.daa.dto.BatchItemOutcome;
import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.RejectionCode;
import com.campus.scheduling.engine.daa.model.RejectionReason;
import com.campus.scheduling.engine.daa.model.RequestAnalysis;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;

/**
 * E2 scheduling facade.
 *
 * <p>This class is intentionally not transactional. {@link #optimizeBatch} treats a missing
 * facility as a rejection by catching {@link ResourceNotFoundException}; inside an outer
 * transaction that exception would mark the whole transaction rollback-only. Each data-service
 * call runs in its own short read-only transaction instead, which is acceptable because the
 * results are advisory.</p>
 */
@Service
public class SchedulingService {

    public static final int MAX_BATCH_SIZE = BatchAllocationOptimizer.MAX_ITEMS;

    private final AlternativesService alternativesService;
    private final RequestValidator requestValidator;
    private final AllocationDecider allocationDecider;
    private final PriorityPolicy priorityPolicy;
    private final FacilityDataService facilityDataService;
    private final BookingDataService bookingDataService;
    private final MaintenanceDataService maintenanceDataService;

    public SchedulingService(AlternativesService alternativesService,
                             RequestValidator requestValidator,
                             AllocationDecider allocationDecider,
                             PriorityPolicy priorityPolicy,
                             FacilityDataService facilityDataService,
                             BookingDataService bookingDataService,
                             MaintenanceDataService maintenanceDataService) {
        this.alternativesService = alternativesService;
        this.requestValidator = requestValidator;
        this.allocationDecider = allocationDecider;
        this.priorityPolicy = priorityPolicy;
        this.facilityDataService = facilityDataService;
        this.bookingDataService = bookingDataService;
        this.maintenanceDataService = maintenanceDataService;
    }

    /** Ranked alternatives for one request (advisory; nothing is booked). */
    public AlternativesResult suggestAlternatives(SchedulingRequest request) {
        return alternativesService.findAlternatives(request);
    }

    /**
     * Plans the best conflict-free allocation of a batch of requests (nothing is booked or changed).
     * Existing confirmed bookings and maintenance windows are fixed; a plan never displaces anything.
     *
     * @throws InvalidRequestException if the batch is empty or larger than {@link #MAX_BATCH_SIZE}
     */
    public BatchAllocationResult optimizeBatch(List<SchedulingRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new InvalidRequestException("At least one request is required.");
        }
        if (requests.size() > MAX_BATCH_SIZE) {
            throw new InvalidRequestException("At most " + MAX_BATCH_SIZE + " requests can be optimized at once.");
        }
        int size = requests.size();

        Map<Integer, List<RejectionReason>> rejections = new HashMap<>();
        Map<Integer, TimeInterval> intervals = new HashMap<>();
        Map<Long, Optional<Facility>> facilityCache = new HashMap<>();
        List<Integer> screened = new ArrayList<>();

        // Step 1: per-request screening (shape, eligibility, capacity, facility state and hours).
        for (int i = 0; i < size; i++) {
            SchedulingRequest request = requests.get(i);
            RequestAnalysis analysis = requestValidator.analyze(request);
            if (!analysis.isValid()) {
                rejections.put(i, invalidReasons(analysis));
                continue;
            }
            Facility facility = facilityCache
                    .computeIfAbsent(request.facilityId(), this::loadFacility)
                    .orElse(null);
            if (facility == null) {
                rejections.put(i, List.of(RejectionReason.of(RejectionCode.FACILITY_NOT_FOUND)));
                continue;
            }
            TimeInterval interval = analysis.interval();
            SlotInspection staticView = new SlotInspection(facility.isActive(),
                    facility.isOpenDuring(interval.start(), interval.end()), List.of(), List.of());
            AllocationDecision screening = allocationDecider.decide(request, facility, staticView);
            if (!screening.isAllocated()) {
                rejections.put(i, screening.rejectionReasons());
                continue;
            }
            intervals.put(i, interval);
            screened.add(i);
        }

        // Step 2: remove requests blocked by maintenance or existing confirmed bookings (two queries per date).
        Map<LocalDate, List<Integer>> byDate = new TreeMap<>();
        for (int idx : screened) {
            byDate.computeIfAbsent(requests.get(idx).date(), date -> new ArrayList<>()).add(idx);
        }
        List<Integer> competing = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Integer>> entry : byDate.entrySet()) {
            LocalDate date = entry.getKey();
            Set<Long> facilityIds = entry.getValue().stream()
                    .map(idx -> requests.get(idx).facilityId())
                    .collect(Collectors.toCollection(TreeSet::new));
            Map<Long, List<BookingSlot>> slotsByFacility = bookingDataService
                    .findActiveSlotsForFacilities(facilityIds, date).stream()
                    .collect(Collectors.groupingBy(BookingSlot::facilityId));
            Map<Long, List<MaintenancePeriod>> maintenanceByFacility =
                    maintenanceDataService.findByFacilitiesOnDate(facilityIds, date);

            for (int idx : entry.getValue()) {
                SchedulingRequest request = requests.get(idx);
                TimeInterval interval = intervals.get(idx);
                List<TimeInterval> maintenance = BlockedIntervals.fromMaintenance(
                        maintenanceByFacility.getOrDefault(request.facilityId(), List.of()), date);
                List<TimeInterval> booked = BlockedIntervals.fromBookings(
                        slotsByFacility.getOrDefault(request.facilityId(), List.of()),
                        request.excludedBookingId());
                if (IntervalConflictDetector.hasConflict(interval, maintenance)) {
                    rejections.put(idx, List.of(RejectionReason.of(RejectionCode.UNDER_MAINTENANCE)));
                } else if (IntervalConflictDetector.hasConflict(interval, booked)) {
                    rejections.put(idx, List.of(RejectionReason.of(RejectionCode.SLOT_OCCUPIED)));
                } else {
                    competing.add(idx);
                }
            }
        }

        // Step 3: optimize the remaining requests per facility and date.
        Map<GroupKey, List<BatchAllocationOptimizer.Item>> groups = new LinkedHashMap<>();
        for (int idx : competing) {
            SchedulingRequest request = requests.get(idx);
            groups.computeIfAbsent(new GroupKey(request.facilityId(), request.date()), key -> new ArrayList<>())
                    .add(new BatchAllocationOptimizer.Item(idx, intervals.get(idx),
                            priorityPolicy.weightOf(request.category())));
        }
        Set<Integer> allocated = new TreeSet<>();
        for (List<BatchAllocationOptimizer.Item> group : groups.values()) {
            Set<Integer> selected = BatchAllocationOptimizer.selectBest(group);
            allocated.addAll(selected);
            for (BatchAllocationOptimizer.Item item : group) {
                if (selected.contains(item.index())) {
                    continue;
                }
                List<Integer> preferred = group.stream()
                        .filter(other -> selected.contains(other.index()))
                        .filter(other -> IntervalConflictDetector.overlaps(item.interval(), other.interval()))
                        .map(BatchAllocationOptimizer.Item::index)
                        .sorted()
                        .toList();
                rejections.put(item.index(), List.of(competingReason(preferred)));
            }
        }

        // Step 4: assemble one outcome per submitted request.
        List<BatchItemOutcome> outcomes = new ArrayList<>(size);
        int allocatedCount = 0;
        long allocatedWeight = 0;
        for (int i = 0; i < size; i++) {
            SchedulingRequest request = requests.get(i);
            int weight = weightOrZero(request);
            if (allocated.contains(i)) {
                outcomes.add(new BatchItemOutcome(i, true, weight,
                        priorityPolicy.policyReference(request.category(), false), List.of()));
                allocatedCount++;
                allocatedWeight += weight;
            } else {
                List<RejectionReason> reasons = rejections.getOrDefault(i,
                        List.of(RejectionReason.of(RejectionCode.INVALID_REQUEST)));
                outcomes.add(new BatchItemOutcome(i, false, weight, null, reasons));
            }
        }
        return new BatchAllocationResult(outcomes, allocatedCount, size - allocatedCount, allocatedWeight);
    }

    private Optional<Facility> loadFacility(Long facilityId) {
        try {
            return Optional.of(facilityDataService.getById(facilityId));
        } catch (ResourceNotFoundException ex) {
            return Optional.empty();
        }
    }

    private int weightOrZero(SchedulingRequest request) {
        return request != null && request.category() != null ? priorityPolicy.weightOf(request.category()) : 0;
    }

    private static List<RejectionReason> invalidReasons(RequestAnalysis analysis) {
        List<RejectionReason> reasons = new ArrayList<>();
        analysis.invalidFields().forEach(violation -> reasons.add(RejectionReason.of(
                RejectionCode.INVALID_REQUEST, violation.field() + ": " + violation.message())));
        analysis.ruleViolations().forEach(message ->
                reasons.add(RejectionReason.of(RejectionCode.INVALID_REQUEST, message)));
        return reasons;
    }

    private static RejectionReason competingReason(List<Integer> preferredIndexes) {
        if (preferredIndexes.isEmpty()) {
            return RejectionReason.of(RejectionCode.COMPETING_REQUEST_PREFERRED);
        }
        String indexes = preferredIndexes.stream().map(String::valueOf).collect(Collectors.joining(", "));
        return RejectionReason.of(RejectionCode.COMPETING_REQUEST_PREFERRED,
                "This request overlaps the request(s) at index " + indexes
                        + ", which the optimizer preferred (higher total priority, then more requests served, "
                        + "then earlier submission).");
    }

    private record GroupKey(Long facilityId, LocalDate date) {
    }
}