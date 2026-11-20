package com.campus.scheduling.engine.daa.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Half-open time interval {@code [start, end)} within one day. {@code start} is always strictly
 * before {@code end}, so an interval is never empty.
 *
 * @param start inclusive start
 * @param end   exclusive end
 */
public record TimeInterval(LocalTime start, LocalTime end) {

    public TimeInterval {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("Interval start must be before its end: " + start + " - " + end);
        }
    }

    public long durationMinutes() {
        return Duration.between(start, end).toMinutes();
    }

    public long durationSeconds() {
        return Duration.between(start, end).getSeconds();
    }

    /**
     * @return true if {@code other} lies entirely inside this interval
     */
    public boolean contains(TimeInterval other) {
        return !other.start.isBefore(start) && !other.end.isAfter(end);
    }

    /**
     * Clips a date-time window to the given calendar day.
     *
     * @return the part of {@code [windowStart, windowEnd)} that falls on {@code date}, or empty if none
     */
    public static Optional<TimeInterval> clipToDay(LocalDateTime windowStart, LocalDateTime windowEnd,
                                                   LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime nextDayStart = date.plusDays(1).atStartOfDay();
        if (!windowStart.isBefore(nextDayStart) || !windowEnd.isAfter(dayStart)) {
            return Optional.empty();
        }
        LocalTime start = windowStart.isAfter(dayStart) ? windowStart.toLocalTime() : LocalTime.MIN;
        LocalTime end = windowEnd.isBefore(nextDayStart) ? windowEnd.toLocalTime() : LocalTime.MAX;
        return start.isBefore(end) ? Optional.of(new TimeInterval(start, end)) : Optional.empty();
    }
}