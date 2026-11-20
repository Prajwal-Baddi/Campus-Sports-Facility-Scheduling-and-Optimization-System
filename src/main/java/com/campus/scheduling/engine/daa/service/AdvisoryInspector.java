package com.campus.scheduling.engine.daa.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;
import com.campus.scheduling.engine.os.concurrency.SlotInspection;

/**
 * Lock-free, read-only slot inspection. Results can be stale by the time the user acts on them.
 */
@Service
@Transactional(readOnly = true)
public class AdvisoryInspector {

    private final BookingDataService bookingDataService;
    private final MaintenanceDataService maintenanceDataService;

    public AdvisoryInspector(BookingDataService bookingDataService,
                             MaintenanceDataService maintenanceDataService) {
        this.bookingDataService = bookingDataService;
        this.maintenanceDataService = maintenanceDataService;
    }

    public SlotInspection inspect(Facility facility, LocalDate date, TimeInterval interval,
                                  Long excludedBookingId) {
        boolean active = facility.isActive();
        boolean withinHours = facility.isOpenDuring(interval.start(), interval.end());
        if (!active || !withinHours) {
            return new SlotInspection(active, withinHours, List.of(), List.of());
        }
        List<MaintenancePeriod> maintenance = maintenanceDataService
                .findOverlapping(facility.getId(), date, interval.start(), interval.end());
        if (!maintenance.isEmpty()) {
            return new SlotInspection(true, true, maintenance, List.of());
        }
        List<Booking> conflicts = bookingDataService
                .findConflicts(facility.getId(), date, interval.start(), interval.end(), excludedBookingId);
        return new SlotInspection(true, true, List.of(), conflicts);
    }
}