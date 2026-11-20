package com.campus.scheduling.engine.daa.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.engine.daa.algorithm.AllocationRanker;
import com.campus.scheduling.engine.daa.algorithm.AlternativeSlotGenerator;
import com.campus.scheduling.engine.daa.algorithm.BlockedIntervals;
import com.campus.scheduling.engine.daa.dto.AlternativeOption;
import com.campus.scheduling.engine.daa.dto.AlternativesResult;
import com.campus.scheduling.engine.daa.model.AllocationDecision;
import com.campus.scheduling.engine.daa.model.AlternativeCandidate;
import com.campus.scheduling.engine.daa.model.RequestAnalysis;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.model.SlotSearchSpec;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;

/**
 * Alternative-slot and alternative-facility search. Advisory: it takes no locks.
 */
@Service
@Transactional(readOnly = true)
public class AlternativesService {

    private final RequestValidator requestValidator;
    private final PriorityPolicy priorityPolicy;
    private final AllocationDecider allocationDecider;
    private final AdvisoryInspector advisoryInspector;
    private final FacilityCompatibilityChecker compatibilityChecker;
    private final FacilityDataService facilityDataService;
    private final BookingDataService bookingDataService;
    private final MaintenanceDataService maintenanceDataService;
    private final SchedulingProperties properties;
    private final Clock clock;

    public AlternativesService(RequestValidator requestValidator,
                               PriorityPolicy priorityPolicy,
                               AllocationDecider allocationDecider,
                               AdvisoryInspector advisoryInspector,
                               FacilityCompatibilityChecker compatibilityChecker,
                               FacilityDataService facilityDataService,
                               BookingDataService bookingDataService,
                               MaintenanceDataService maintenanceDataService,
                               SchedulingProperties properties,
                               Clock clock) {
        this.requestValidator = requestValidator;
        this.priorityPolicy = priorityPolicy;
        this.allocationDecider = allocationDecider;
        this.advisoryInspector = advisoryInspector;
        this.compatibilityChecker = compatibilityChecker;
        this.facilityDataService = facilityDataService;
        this.bookingDataService = bookingDataService;
        this.maintenanceDataService = maintenanceDataService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @throws com.campus.scheduling.common.exception.InvalidRequestException        malformed request (400)
     * @throws com.campus.scheduling.common.exception.BusinessRuleViolationException scheduling rule broken (422)
     * @throws com.campus.scheduling.common.exception.OperationNotPermittedException  category not allowed (403)
     * @throws com.campus.scheduling.common.exception.ResourceNotFoundException      unknown facility (404)
     */
    public AlternativesResult findAlternatives(SchedulingRequest request) {
        RequestAnalysis analysis = requestValidator.requireValid(request);
        TimeInterval requested = analysis.interval();
        priorityPolicy.requireCategoryAllowed(request.requesterRole(), request.category());

        Facility facility = facilityDataService.getById(request.facilityId());
        int participants = request.participantCount();
        LocalDate date = request.date();

        SlotInspection inspection = advisoryInspector.inspect(facility, date, requested, request.excludedBookingId());
        AllocationDecision decision = allocationDecider.decide(request, facility, inspection);
        boolean requestedAvailable = decision.outcome() == AllocationDecision.Outcome.ALLOCATE;

        SchedulingProperties.Alternatives limits = properties.alternatives();

        List<Facility> searchFacilities = new ArrayList<>();
        if (facility.isActive() && compatibilityChecker.hasCapacityFor(facility, participants)) {
            searchFacilities.add(facility);
        }
        if (limits.maxAlternativeFacilities() > 0) {
            List<Facility> others = facilityDataService
                    .findAlternativeCandidates(facility.getSportType(), participants, facility.getId());
            searchFacilities.addAll(compatibilityChecker
                    .selectCompatible(facility, others, participants, limits.maxAlternativeFacilities()));
        }
        if (searchFacilities.isEmpty()) {
            return new AlternativesResult(requestedAvailable, decision, List.of());
        }

        Set<Long> facilityIds = searchFacilities.stream()
                .map(Facility::getId)
                .collect(Collectors.toCollection(TreeSet::new));
        Map<Long, List<BookingSlot>> slotsByFacility = bookingDataService
                .findActiveSlotsForFacilities(facilityIds, date).stream()
                .collect(Collectors.groupingBy(BookingSlot::facilityId));
        Map<Long, List<MaintenancePeriod>> maintenanceByFacility =
                maintenanceDataService.findByFacilitiesOnDate(facilityIds, date);

        LocalDateTime now = LocalDateTime.now(clock);
        LocalTime earliestStart = date.equals(now.toLocalDate()) ? now.toLocalTime() : null;

        List<AlternativeCandidate> candidates = new ArrayList<>();
        for (Facility searched : searchFacilities) {
            boolean original = searched.getId().equals(facility.getId());
            List<TimeInterval> blocked = BlockedIntervals.combined(
                    slotsByFacility.getOrDefault(searched.getId(), List.of()),
                    maintenanceByFacility.getOrDefault(searched.getId(), List.of()),
                    date, request.excludedBookingId());
            SlotSearchSpec spec = new SlotSearchSpec(requested, searched.getOpeningTime(),
                    searched.getClosingTime(), earliestStart, properties.slotGranularityMinutes(),
                    limits.timeSearchRadiusMinutes(), limits.maxResults(), !original);
            for (TimeInterval interval : AlternativeSlotGenerator.generate(spec, blocked)) {
                candidates.add(new AlternativeCandidate(searched.getId(), searched.getName(),
                        searched.getLocation(), searched.getCapacity(), searched.getRestrictions(), interval));
            }
        }

        AllocationRanker.Context context = new AllocationRanker.Context(
                facility.getId(), facility.getLocation(), date, requested.start(), participants);
        List<AlternativeOption> ranked = AllocationRanker.rank(context, candidates, limits.maxResults());
        return new AlternativesResult(requestedAvailable, decision, ranked);
    }
}