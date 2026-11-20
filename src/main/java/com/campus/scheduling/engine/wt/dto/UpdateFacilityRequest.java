package com.campus.scheduling.engine.wt.dto;

import java.time.LocalTime;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Partial facility update. At least one field must be present. If only one of the two times is sent,
 * the combined result is validated by the service.
 */
@StartBeforeEnd(start = "openingTime", end = "closingTime", message = "Opening time must be before closing time.")
public record UpdateFacilityRequest(
        @Size(max = 100) String name,
        SportType sportType,
        @Size(max = 255) String location,
        @Min(1) @Max(10000) Integer capacity,
        LocalTime openingTime,
        LocalTime closingTime,
        Boolean active,
        @Size(max = 1000) String restrictions) {

    public boolean isEmpty() {
        return name == null && sportType == null && location == null && capacity == null
                && openingTime == null && closingTime == null && active == null && restrictions == null;
    }
}