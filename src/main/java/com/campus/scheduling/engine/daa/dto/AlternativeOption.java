package com.campus.scheduling.engine.daa.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A ranked alternative to the requested slot.
 *
 * @param rank              1 is the best option
 * @param facilityId        facility offering the slot
 * @param facilityName      its name
 * @param location          its location
 * @param capacity          its capacity
 * @param restrictions      facility restrictions the user should read, or {@code null}
 * @param date              booking date
 * @param startTime         start (inclusive)
 * @param endTime           end (exclusive)
 * @param sameFacility      true if this is the originally requested facility
 * @param startShiftMinutes alternative start minus requested start (negative means earlier)
 * @param score             ranking cost; lower is better
 */
public record AlternativeOption(
        int rank,
        Long facilityId,
        String facilityName,
        String location,
        int capacity,
        String restrictions,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        boolean sameFacility,
        int startShiftMinutes,
        double score) {
}