package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;

/**
 * Facility as returned by the API.
 */
public record FacilityResponse(
        Long id,
        String name,
        SportType sportType,
        String location,
        int capacity,
        LocalTime openingTime,
        LocalTime closingTime,
        boolean active,
        String restrictions,
        Instant createdAt,
        Instant updatedAt) {

    public static FacilityResponse from(Facility facility) {
        return new FacilityResponse(facility.getId(), facility.getName(), facility.getSportType(),
                facility.getLocation(), facility.getCapacity(), facility.getOpeningTime(),
                facility.getClosingTime(), facility.isActive(), facility.getRestrictions(),
                facility.getCreatedAt(), facility.getUpdatedAt());
    }
}