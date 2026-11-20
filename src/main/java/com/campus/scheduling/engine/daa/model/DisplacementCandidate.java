package com.campus.scheduling.engine.daa.model;

import java.time.LocalDateTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.engine.dbms.entity.Booking;

/**
 * A confirmed booking that a priority override would displace.
 *
 * @param bookingId      the booking
 * @param category       its category
 * @param priorityWeight the weight captured when the booking was made
 * @param startDateTime  when the booking starts (campus-local)
 */
public record DisplacementCandidate(
        Long bookingId,
        BookingCategory category,
        int priorityWeight,
        LocalDateTime startDateTime) {

    public static DisplacementCandidate from(Booking booking) {
        return new DisplacementCandidate(booking.getId(), booking.getCategory(),
                booking.getPriorityWeight(), booking.startDateTime());
    }
}