package com.campus.scheduling.engine.wt.dto;

import java.time.LocalTime;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request to create a facility. Times are campus-local, for example {@code "06:00"}.
 */
@StartBeforeEnd(start = "openingTime", end = "closingTime", message = "Opening time must be before closing time.")
public record CreateFacilityRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull SportType sportType,
        @NotBlank @Size(max = 255) String location,
        @NotNull @Min(1) @Max(10000) Integer capacity,
        @NotNull LocalTime openingTime,
        @NotNull LocalTime closingTime,
        @Size(max = 1000) String restrictions) {
}