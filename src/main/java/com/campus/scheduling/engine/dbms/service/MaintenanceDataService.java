package com.campus.scheduling.engine.dbms.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.repository.MaintenancePeriodRepository;

/**
 * E4 data access for facility maintenance windows.
 */
@Service
@Transactional(readOnly = true)
public class MaintenanceDataService {

    private final MaintenancePeriodRepository maintenancePeriodRepository;
    private final FacilityDataService facilityDataService;

    public MaintenanceDataService(MaintenancePeriodRepository maintenancePeriodRepository,
                                  FacilityDataService facilityDataService) {
        this.maintenancePeriodRepository = maintenancePeriodRepository;
        this.facilityDataService = facilityDataService;
    }

    @Transactional
    public MaintenancePeriod create(Long facilityId, LocalDateTime start, LocalDateTime end, String reason) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new InvalidRequestException("Maintenance start must be before its end.");
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("A maintenance reason is required.");
        }
        Facility facility = facilityDataService.getById(facilityId);
        return maintenancePeriodRepository.save(new MaintenancePeriod(facility, start, end, reason.trim()));
    }

    /**
     * @return true if a maintenance window of the facility overlaps the booking interval [start, end) on {@code date}
     */
    public boolean hasOverlap(Long facilityId, LocalDate date, LocalTime start, LocalTime end) {
        return maintenancePeriodRepository.countOverlapping(facilityId, date.atTime(start), date.atTime(end)) > 0;
    }

    /**
     * Maintenance windows of the facility overlapping the booking interval [start, end) on {@code date}.
     */
    public List<MaintenancePeriod> findOverlapping(Long facilityId, LocalDate date, LocalTime start, LocalTime end) {
        return maintenancePeriodRepository.findOverlapping(facilityId, date.atTime(start), date.atTime(end));
    }

    /**
     * Maintenance windows touching the given calendar day, grouped by facility id. Facilities without
     * maintenance that day are absent from the map. One query serves any number of facilities.
     */
    public Map<Long, List<MaintenancePeriod>> findByFacilitiesOnDate(Collection<Long> facilityIds, LocalDate date) {
        if (facilityIds == null || facilityIds.isEmpty()) {
            return Map.of();
        }
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
        return maintenancePeriodRepository.findOverlappingForFacilities(facilityIds, dayStart, dayEnd).stream()
                .collect(Collectors.groupingBy(period -> period.getFacility().getId()));
    }
}