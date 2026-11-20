package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import com.campus.scheduling.engine.daa.model.TimeInterval;

/**
 * E2 availability computation: operating window minus blocked intervals.
 */
public final class FreeWindowCalculator {

    private FreeWindowCalculator() {
    }

    /**
     * @param opening facility opening time
     * @param closing facility closing time
     * @param blocked occupied or unavailable intervals in any order; they may overlap or extend
     *                beyond the operating window
     * @return the free windows inside {@code [opening, closing)}, earliest first
     * @throws IllegalArgumentException if {@code opening} is not before {@code closing}
     */
    public static List<TimeInterval> freeWindows(LocalTime opening, LocalTime closing,
                                                 Collection<TimeInterval> blocked) {
        if (!opening.isBefore(closing)) {
            throw new IllegalArgumentException("Opening time must be before closing time.");
        }
        List<TimeInterval> sorted = blocked.stream()
                .sorted(Comparator.comparing(TimeInterval::start).thenComparing(TimeInterval::end))
                .toList();

        List<TimeInterval> free = new ArrayList<>();
        LocalTime cursor = opening;
        for (TimeInterval interval : sorted) {
            if (!cursor.isBefore(closing)) {
                break;
            }
            if (!interval.end().isAfter(cursor)) {
                continue; // entirely before the cursor
            }
            if (interval.start().isAfter(cursor)) {
                LocalTime windowEnd = interval.start().isBefore(closing) ? interval.start() : closing;
                free.add(new TimeInterval(cursor, windowEnd));
            }
            cursor = interval.end();
        }
        if (cursor.isBefore(closing)) {
            free.add(new TimeInterval(cursor, closing));
        }
        return free;
    }
}