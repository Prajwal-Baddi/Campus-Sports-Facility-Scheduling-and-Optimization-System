package com.campus.scheduling.engine.wt.dto;

import java.time.LocalTime;

import com.campus.scheduling.engine.daa.model.TimeInterval;

/**
 * A time window {@code [startTime, endTime)} on one day.
 */
public record TimeWindowResponse(LocalTime startTime, LocalTime endTime) {

    public static TimeWindowResponse from(TimeInterval interval) {
        return new TimeWindowResponse(interval.start(), interval.end());
    }
}