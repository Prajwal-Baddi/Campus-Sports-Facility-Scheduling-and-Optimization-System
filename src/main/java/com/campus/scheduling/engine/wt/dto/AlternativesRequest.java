package com.campus.scheduling.engine.wt.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Asks for alternatives to a requested slot. When rescheduling, {@code excludeBookingId} names the
 * caller's own booking so that it does not block its own replacement.
 */
@StartBeforeEnd(start = "startTime", end = "endTime", message = "The end time must be after the start time.")
public record AlternativesRequest(
        @NotNull @Positive Long facilityId,
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull @Min(1) @Max(10000) Integer participantCount,
        @NotNull BookingCategory category,
        Boolean overrideRequested,
        @Size(max = 500) String overrideReason,
        @Positive Long excludeBookingId) {
}