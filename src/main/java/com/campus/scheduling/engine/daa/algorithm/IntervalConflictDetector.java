package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.query.BookingSlot;

/**
 * E2 conflict detection with half-open intervals.
 *
 * <p>Two intervals on the same facility and date conflict when
 * {@code requestedStart < existingEnd && existingStart < requestedEnd}. Adjacent intervals
 * (one ends exactly when the next starts) do not conflict.</p>
 */
public final class IntervalConflictDetector {

    private IntervalConflictDetector() {
    }

    /**
     * The overlap rule for two half-open intervals.
     */
    public static boolean overlaps(LocalTime requestedStart, LocalTime requestedEnd,
                                   LocalTime existingStart, LocalTime existingEnd) {
        return requestedStart.isBefore(existingEnd) && existingStart.isBefore(requestedEnd);
    }

    public static boolean overlaps(TimeInterval requested, TimeInterval existing) {
        return overlaps(requested.start(), requested.end(), existing.start(), existing.end());
    }

    /**
     * @return true if the requested interval overlaps any of the blocked intervals
     */
    public static boolean hasConflict(TimeInterval requested, Collection<TimeInterval> blocked) {
        for (TimeInterval other : blocked) {
            if (overlaps(requested, other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Booking slots of {@code facilityId} that overlap the requested interval.
     *
     * @param slots             occupied slots of one date, already limited to blocking statuses
     * @param excludedBookingId booking to ignore (the one being rescheduled), or {@code null}
     */
    public static List<BookingSlot> findConflictingSlots(Long facilityId, TimeInterval requested,
                                                         Collection<BookingSlot> slots, Long excludedBookingId) {
        return slots.stream()
                .filter(slot -> Objects.equals(slot.facilityId(), facilityId))
                .filter(slot -> excludedBookingId == null || !excludedBookingId.equals(slot.bookingId()))
                .filter(slot -> overlaps(requested.start(), requested.end(), slot.startTime(), slot.endTime()))
                .toList();
    }

    public static boolean hasConflictingSlot(Long facilityId, TimeInterval requested,
                                             Collection<BookingSlot> slots, Long excludedBookingId) {
        return !findConflictingSlots(facilityId, requested, slots, excludedBookingId).isEmpty();
    }

    /**
     * @return the interval occupied by a booking slot
     */
    public static TimeInterval intervalOf(BookingSlot slot) {
        return new TimeInterval(slot.startTime(), slot.endTime());
    }
}