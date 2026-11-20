package com.campus.scheduling.engine.os.concurrency;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.MaintenanceDataService;

/**
 * E3 consistency checks, performed after the facility lock is held.
 *
 * <p>Because the facility lock is held, no other transaction can add, move or release a booking
 * on this facility until the current transaction ends, so the result of an inspection stays
 * valid for the rest of the transaction.</p>
 */
@Service
public class BookingConsistencyChecker {

    private final BookingDataService bookingDataService;
    private final MaintenanceDataService maintenanceDataService;
    private final TransactionLockRegistry lockRegistry;

    public BookingConsistencyChecker(BookingDataService bookingDataService,
                                     MaintenanceDataService maintenanceDataService,
                                     TransactionLockRegistry lockRegistry) {
        this.bookingDataService = bookingDataService;
        this.maintenanceDataService = maintenanceDataService;
        this.lockRegistry = lockRegistry;
    }

    /**
     * Inspects the half-open interval [start, end) on {@code date}.
     *
     * @param facility          the facility, already locked through {@link BookingLockService}
     * @param excludedBookingId booking to ignore (the one being rescheduled), or {@code null}
     * @throws IllegalStateException   if the facility lock is not held by this transaction
     * @throws InvalidRequestException if the date or interval is missing or inverted
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public SlotInspection inspect(Facility facility, LocalDate date, LocalTime start, LocalTime end,
                                  Long excludedBookingId) {
        lockRegistry.requireFacilityLock(facility.getId());
        if (date == null || start == null || end == null || !start.isBefore(end)) {
            throw new InvalidRequestException("A date and a start time before the end time are required.");
        }

        boolean active = facility.isActive();
        boolean withinHours = facility.isOpenDuring(start, end);
        if (!active || !withinHours) {
            return new SlotInspection(active, withinHours, List.of(), List.of());
        }

        List<MaintenancePeriod> maintenance =
                maintenanceDataService.findOverlapping(facility.getId(), date, start, end);
        if (!maintenance.isEmpty()) {
            return new SlotInspection(true, true, maintenance, List.of());
        }

        List<Booking> conflicts =
                bookingDataService.findConflicts(facility.getId(), date, start, end, excludedBookingId);
        return new SlotInspection(true, true, List.of(), conflicts);
    }

    /**
     * Inspects the slot and throws unless it is completely free.
     *
     * @throws BusinessRuleViolationException if the facility is inactive, closed, or under maintenance (HTTP 422)
     * @throws BookingConflictException       if a blocking booking overlaps the interval (HTTP 409)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireSlotAvailable(Facility facility, LocalDate date, LocalTime start, LocalTime end,
                                     Long excludedBookingId) {
        SlotInspection inspection = inspect(facility, date, start, end, excludedBookingId);
        if (inspection.hasRuleViolation()) {
            throw new BusinessRuleViolationException(inspection.ruleViolationMessage());
        }
        if (inspection.hasConflicts()) {
            throw new BookingConflictException();
        }
    }
}