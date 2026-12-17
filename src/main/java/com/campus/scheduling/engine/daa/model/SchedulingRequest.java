package com.campus.scheduling.engine.daa.model;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;

/**
 * A request to book (or reschedule into) a time slot.
 *
 * @param requesterId       id of the authenticated user making the request
 * @param requesterRole     role of the authenticated user
 * @param facilityId        requested facility
 * @param date              requested date (campus-local)
 * @param startTime         requested start, inclusive
 * @param endTime           requested end, exclusive
 * @param participantCount  number of participants
 * @param category          booking category
 * @param purpose           optional description (at most 255 characters)
 * @param overrideRequested whether the requester asks to displace lower-priority bookings
 * @param overrideReason    written justification, required when an override is requested
 * @param excludedBookingId the booking being rescheduled (ignored in conflict checks), or {@code null}
 * @param verifiedInstitutionalEmail whether the server verified the requester's KLE Tech affiliation
 */
public record SchedulingRequest(
        Long requesterId,
        Role requesterRole,
        Long facilityId,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        Integer participantCount,
        BookingCategory category,
        String purpose,
        boolean overrideRequested,
        String overrideReason,
        Long excludedBookingId,
        boolean verifiedInstitutionalEmail) {

    public SchedulingRequest(Long requesterId, Role requesterRole, Long facilityId, LocalDate date,
                             LocalTime startTime, LocalTime endTime, Integer participantCount,
                             BookingCategory category, String purpose, boolean overrideRequested,
                             String overrideReason, Long excludedBookingId) {
        this(requesterId, requesterRole, facilityId, date, startTime, endTime, participantCount,
                category, purpose, overrideRequested, overrideReason, excludedBookingId, false);
    }

    public SchedulingRequest withVerifiedInstitutionalEmail(boolean verified) {
        return new SchedulingRequest(requesterId, requesterRole, facilityId, date, startTime, endTime,
                participantCount, category, purpose, overrideRequested, overrideReason, excludedBookingId, verified);
    }
}