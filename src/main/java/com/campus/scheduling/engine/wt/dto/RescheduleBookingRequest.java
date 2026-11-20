package com.campus.scheduling.engine.wt.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * New date and time for an existing booking on the same facility.
 */
@StartBeforeEnd(start = "newStartTime", end = "newEndTime", message = "The end time must be after the start time.")
public record RescheduleBookingRequest(
        @NotNull LocalDate newDate,
        @NotNull LocalTime newStartTime,
        @NotNull LocalTime newEndTime,
        @Size(max = 500) String reason) {
}