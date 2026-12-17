package com.campus.scheduling.engine.wt.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * A request to be planned. {@code requesterRole} is optional: it is the role on whose behalf the
 * request is evaluated (for category eligibility) and defaults to the caller's own role.
 * With a requester ID, the stored account supplies both role and email eligibility.
 */
@StartBeforeEnd(start = "startTime", end = "endTime", message = "The end time must be after the start time.")
public record OptimizeItem(
        @NotNull @Positive Long facilityId,
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull @Min(1) @Max(10000) Integer participantCount,
        @NotNull BookingCategory category,
        Role requesterRole,
        @Positive Long requesterId) {
}