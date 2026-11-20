package com.campus.scheduling.engine.os.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.engine.dbms.entity.Booking;

/**
 * Detached snapshot of a booking.
 */
public record BookingView(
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

    /**
     * Must be called while the persistence context is open (inside the transaction).
     */
    public static BookingView from(Booking booking) {
        return new BookingView(
                booking.getId(),
                booking.getUser().getId(),
                booking.getFacility().getId(),
                booking.getFacility().getName(),
                booking.getBookingDate(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getParticipantCount(),
                booking.getCategory(),
                booking.getStatus(),
                booking.getPriorityWeight(),
                booking.getPolicyReference(),
                booking.getPurpose(),
                booking.getStatusReason(),
                booking.getCreatedAt(),
                booking.getUpdatedAt());
    }
}