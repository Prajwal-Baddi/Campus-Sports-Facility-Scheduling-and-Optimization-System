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
 * Request to book {@code [startTime, endTime)} on {@code date}. Times are campus-local,
 * for example {@code "18:00"}. To displace lower-priority bookings an authorized faculty member or administrator sets
 * {@code overrideRequested} and gives a written {@code overrideReason}.
 */
@StartBeforeEnd(start = "startTime", end = "endTime", message = "The end time must be after the start time.")
public record CreateBookingRequest(
        @NotNull @Positive Long facilityId,
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull @Min(1) @Max(10000) Integer participantCount,
        @NotNull BookingCategory category,
        @Size(max = 255) String purpose,
        Boolean overrideRequested,
        @Size(max = 500) String overrideReason) {
}