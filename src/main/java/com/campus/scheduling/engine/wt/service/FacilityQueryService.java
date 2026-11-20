package com.campus.scheduling.engine.wt.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.daa.algorithm.BlockedIntervals;
import com.campus.scheduling.engine.daa.algorithm.FreeWindowCalculator;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.dbms.query.FacilitySearchCriteria;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;
import com.campus.scheduling.engine.wt.dto.FacilityAvailability;
import com.campus.scheduling.engine.wt.dto.FacilityResponse;
import com.campus.scheduling.engine.wt.dto.TimeWindowResponse;

/**
 * E1 read services for facilities. Non-admin callers only see active facilities.
 */
@Service
@Transactional(readOnly = true)
public class FacilityQueryService {

    private static final int SECONDS_PER_DAY = 24 * 60 * 60;

    private final FacilityDataService facilityDataService;
    private final BookingDataService bookingDataService;
    private final MaintenanceDataService maintenanceDataService;
    private final SchedulingProperties properties;
    private final Clock clock;

    public FacilityQueryService(FacilityDataService facilityDataService,
                                BookingDataService bookingDataService,
                                MaintenanceDataService maintenanceDataService,
                                SchedulingProperties properties,
                                Clock clock) {
        this.facilityDataService = facilityDataService;
        this.bookingDataService = bookingDataService;
        this.maintenanceDataService = maintenanceDataService;
        this.properties = properties;
        this.clock = clock;
    }

    public PageResponse<FacilityResponse> list(FacilitySearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(facilityDataService.search(criteria, pageable), FacilityResponse::from);
    }

    /**
     * @param includeInactive true for administrators
     * @throws ResourceNotFoundException if the facility does not exist, or is inactive and the caller is not an admin
     */
    public FacilityResponse get(Long id, boolean includeInactive) {
        return FacilityResponse.from(requireVisible(id, includeInactive));
    }

    /**
     * Free windows of one facility or of every matching facility on {@code date}.
     *
     * @param facilityId      a single facility, or {@code null} to list facilities (paged)
     * @param sportType       optional sport filter
     * @param includeInactive true for administrators
     * @throws BusinessRuleViolationException if the date is in the past or beyond the advance-booking window (422)
     */
    public PageResponse<FacilityAvailability> availability(LocalDate date, Long facilityId, SportType sportType,
                                                           Pageable pageable, boolean includeInactive) {
        validateDate(date);

        Page<Facility> page;
        if (facilityId != null) {
            Facility facility = requireVisible(facilityId, includeInactive);
            page = (sportType != null && facility.getSportType() != sportType)
                    ? new PageImpl<>(List.of())
                    : new PageImpl<>(List.of(facility));
        } else {
            FacilitySearchCriteria criteria =
                    new FacilitySearchCriteria(sportType, includeInactive ? null : Boolean.TRUE, null, null);
            page = facilityDataService.search(criteria, pageable);
        }

        Set<Long> activeIds = page.getContent().stream()
                .filter(Facility::isActive)
                .map(Facility::getId)
                .collect(Collectors.toSet());
        Map<Long, List<BookingSlot>> slotsByFacility = bookingDataService
                .findActiveSlotsForFacilities(activeIds, date).stream()
                .collect(Collectors.groupingBy(BookingSlot::facilityId));
        Map<Long, List<MaintenancePeriod>> maintenanceByFacility =
                maintenanceDataService.findByFacilitiesOnDate(activeIds, date);
        List<TimeInterval> elapsed = elapsedTime(date);

        return PageResponse.from(page, facility -> {
            if (!facility.isActive()) {
                return toAvailability(facility, date, false, List.of());
            }
            List<TimeInterval> blocked = new java.util.ArrayList<>(BlockedIntervals.combined(
                    slotsByFacility.getOrDefault(facility.getId(), List.of()),
                    maintenanceByFacility.getOrDefault(facility.getId(), List.of()),
                    date, null));
            blocked.addAll(elapsed);
            List<TimeInterval> free = FreeWindowCalculator.freeWindows(
                    facility.getOpeningTime(), facility.getClosingTime(), blocked);
            return toAvailability(facility, date, true, free);
        });
    }

    private Facility requireVisible(Long id, boolean includeInactive) {
        Facility facility = facilityDataService.getById(id);
        if (!facility.isActive() && !includeInactive) {
            throw new ResourceNotFoundException("Facility", id);
        }
        return facility;
    }

    private void validateDate(LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        if (date.isBefore(today)) {
            throw new BusinessRuleViolationException("Availability can only be requested for today or a later date.");
        }
        if (date.isAfter(today.plusDays(properties.maxAdvanceBookingDays()))) {
            throw new BusinessRuleViolationException("Availability is only shown up to "
                    + properties.maxAdvanceBookingDays() + " days ahead.");
        }
    }

    /**
     * For today: everything up to the next slot boundary is unavailable, because bookings cannot
     * start in the past. For any other date: nothing.
     */
    private List<TimeInterval> elapsedTime(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!date.equals(now.toLocalDate())) {
            return List.of();
        }
        int granularitySeconds = properties.slotGranularityMinutes() * 60;
        int seconds = now.toLocalTime().toSecondOfDay();
        int boundary = ((seconds + granularitySeconds - 1) / granularitySeconds) * granularitySeconds;
        if (boundary >= SECONDS_PER_DAY) {
            return List.of(new TimeInterval(LocalTime.MIN, LocalTime.MAX));
        }
        if (boundary == 0) {
            return List.of();
        }
        return List.of(new TimeInterval(LocalTime.MIN, LocalTime.ofSecondOfDay(boundary)));
    }

    private static FacilityAvailability toAvailability(Facility facility, LocalDate date, boolean bookable,
                                                       List<TimeInterval> free) {
        return new FacilityAvailability(facility.getId(), facility.getName(), facility.getSportType(),
                facility.getLocation(), date, facility.getOpeningTime(), facility.getClosingTime(),
                bookable, free.stream().map(TimeWindowResponse::from).toList());
    }
}