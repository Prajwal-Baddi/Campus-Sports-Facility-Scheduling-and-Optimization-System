package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;
import com.campus.scheduling.engine.dbms.query.BookingSlot;

/**
 * Builds blocked-interval lists for one facility and one date.
 */
public final class BlockedIntervals {

    private BlockedIntervals() {
    }

    /**
     * @param slots             occupied slots (already limited to blocking statuses)
     * @param excludedBookingId booking to ignore (the one being rescheduled), or {@code null}
     */
    public static List<TimeInterval> fromBookings(Collection<BookingSlot> slots, Long excludedBookingId) {
        return slots.stream()
                .filter(slot -> excludedBookingId == null || !excludedBookingId.equals(slot.bookingId()))
                .map(IntervalConflictDetector::intervalOf)
                .toList();
    }

    /**
     * The part of each maintenance window that falls on {@code date}.
     */
    public static List<TimeInterval> fromMaintenance(Collection<MaintenancePeriod> periods, LocalDate date) {
        return periods.stream()
                .map(period -> TimeInterval.clipToDay(period.getStartDateTime(), period.getEndDateTime(), date))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Bookings and maintenance together.
     */
    public static List<TimeInterval> combined(Collection<BookingSlot> slots, Collection<MaintenancePeriod> periods,
                                              LocalDate date, Long excludedBookingId) {
        List<TimeInterval> all = new ArrayList<>(fromBookings(slots, excludedBookingId));
        all.addAll(fromMaintenance(periods, date));
        return all;
    }
}