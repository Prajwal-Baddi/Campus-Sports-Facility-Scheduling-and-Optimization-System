package com.campus.scheduling.engine.wt.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.campus.scheduling.common.enums.SportType;

/**
 * Free windows of a facility on a date. Advisory: a window can be taken before it is booked.
 *
 * @param bookable    false if the facility is inactive (then {@code freeWindows} is empty)
 * @param freeWindows windows inside operating hours with no confirmed booking, maintenance, or
 *                    (for today) time that has already passed; earliest first
 * @param overrideWindows windows that may be reviewed for an override, including free time
 */
public record FacilityAvailability(
        Long facilityId,
        String facilityName,
        SportType sportType,
        String location,
        LocalDate date,
        LocalTime openingTime,
        LocalTime closingTime,
        boolean bookable,
        List<TimeWindowResponse> freeWindows,
        List<TimeWindowResponse> overrideWindows) {

    public FacilityAvailability {
        freeWindows = List.copyOf(freeWindows);
        overrideWindows = List.copyOf(overrideWindows);
    }
}