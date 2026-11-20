package com.campus.scheduling.engine.daa.model;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Inputs for generating alternative start times of the same duration on one facility and date.
 *
 * @param requested          the interval originally asked for; its duration is kept for every alternative
 * @param openingTime        facility opening time
 * @param closingTime        facility closing time
 * @param earliestStart      earliest permitted start (for example "now" when searching today), or {@code null}
 * @param granularityMinutes candidate starts fall on multiples of this many minutes since midnight
 * @param radiusMinutes      maximum distance of a candidate start from the requested start
 * @param maxResults         maximum number of candidates returned
 * @param includeRequested   whether the requested interval itself may be returned if it is free
 *                           (true when searching another facility, false for the original facility)
 */
public record SlotSearchSpec(
        TimeInterval requested,
        LocalTime openingTime,
        LocalTime closingTime,
        LocalTime earliestStart,
        int granularityMinutes,
        int radiusMinutes,
        int maxResults,
        boolean includeRequested) {

    public SlotSearchSpec {
        Objects.requireNonNull(requested, "requested");
        Objects.requireNonNull(openingTime, "openingTime");
        Objects.requireNonNull(closingTime, "closingTime");
        if (!openingTime.isBefore(closingTime)) {
            throw new IllegalArgumentException("Opening time must be before closing time.");
        }
        if (granularityMinutes < 1 || radiusMinutes < 0 || maxResults < 1) {
            throw new IllegalArgumentException("Granularity and max results must be positive; radius must not be negative.");
        }
    }
}