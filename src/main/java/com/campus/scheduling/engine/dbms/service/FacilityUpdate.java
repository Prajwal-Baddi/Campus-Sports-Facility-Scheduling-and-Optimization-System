package com.campus.scheduling.engine.dbms.service;

import java.time.LocalTime;

import com.campus.scheduling.common.enums.SportType;

/**
 * Partial facility update. {@code null} fields are left unchanged. A blank {@code restrictions}
 * value clears the restrictions.
 */
public record FacilityUpdate(
        String name,
        SportType sportType,
        String location,
        Integer capacity,
        LocalTime openingTime,
        LocalTime closingTime,
        Boolean active,
        String restrictions) {
}