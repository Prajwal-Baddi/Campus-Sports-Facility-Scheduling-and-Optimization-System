package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.os.service.BookingView;

/**
 * Booking as returned by the API. The interval is the half-open range {@code [startTime, endTime)}.
 */
public record BookingResponse(
        Long id,
        Long userId,
        Long facilityId,
        String facilityName,
        LocalDate bookingDate,
        LocalTime startTime,
        LocalTime endTime,
        int participantCount,
        BookingCategory category,
        BookingStatus status,
        int priorityWeight,
        String policyReference,
        String purpose,
        String statusReason,
        Instant createdAt,
        Instant updatedAt) {

    public static BookingResponse from(BookingView view) {
        return new BookingResponse(view.id(), view.userId(), view.facilityId(), view.facilityName(),
                view.bookingDate(), view.startTime(), view.endTime(), view.participantCount(),
                view.category(), view.status(), view.priorityWeight(), view.policyReference(),
                view.purpose(), view.statusReason(), view.createdAt(), view.updatedAt());
    }

    /**
     * Must be called while the persistence context is open; user and facility must be loaded.
     */
    public static BookingResponse from(Booking booking) {
        return from(BookingView.from(booking));
    }
}