package com.campus.scheduling.engine.dbms.query;

import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;

/**
 * Projection of an occupied time slot, the half-open interval {@code [startTime, endTime)}.
 *
 * @param facilityId     facility the slot belongs to
 * @param bookingId      booking that occupies the slot
 * @param startTime      inclusive start
 * @param endTime        exclusive end
 * @param category       booking category
 * @param priorityWeight priority weight captured when the booking was made
 */
public record BookingSlot(
        Long facilityId,
        Long bookingId,
        LocalTime startTime,
        LocalTime endTime,
        BookingCategory category,
        Integer priorityWeight) {
}