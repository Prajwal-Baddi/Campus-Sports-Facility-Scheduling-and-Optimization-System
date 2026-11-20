package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import com.campus.scheduling.engine.daa.model.SlotSearchSpec;
import com.campus.scheduling.engine.daa.model.TimeInterval;

/**
 * E2 alternative time-slot generation for a single facility and date.
 *
 * <p>Complexity: O(C x B) where C is the number of candidate starts in the search radius and B the
 * number of blocked intervals. With 30-minute granularity C is at most a few dozen.</p>
 */
public final class AlternativeSlotGenerator {

    private static final int SECONDS_PER_MINUTE = 60;

    private AlternativeSlotGenerator() {
    }

    /**
     * @param spec    what was requested and the search limits
     * @param blocked intervals that are not available on the date (confirmed bookings and the part of
     *                any maintenance window that falls on the date)
     * @return free intervals of the requested duration, closest to the requested start first
     */
    public static List<TimeInterval> generate(SlotSearchSpec spec, Collection<TimeInterval> blocked) {
        TimeInterval requested = spec.requested();
        int durationSeconds = (int) requested.durationSeconds();
        int granularitySeconds = spec.granularityMinutes() * SECONDS_PER_MINUTE;
        int radiusSeconds = spec.radiusMinutes() * SECONDS_PER_MINUTE;

        int requestedStart = requested.start().toSecondOfDay();
        int opening = spec.openingTime().toSecondOfDay();
        int closing = spec.closingTime().toSecondOfDay();
        int earliest = spec.earliestStart() == null ? 0 : spec.earliestStart().toSecondOfDay();

        int lowest = Math.max(Math.max(opening, requestedStart - radiusSeconds), earliest);
        int highest = Math.min(closing - durationSeconds, requestedStart + radiusSeconds);
        if (highest < lowest) {
            return List.of();
        }

        // First start on the granularity grid that is not before the lower bound.
        int firstStart = ((lowest + granularitySeconds - 1) / granularitySeconds) * granularitySeconds;

        List<Candidate> candidates = new ArrayList<>();
        for (int start = firstStart; start <= highest; start += granularitySeconds) {
            if (!spec.includeRequested() && start == requestedStart) {
                continue;
            }
            TimeInterval candidate = new TimeInterval(
                    LocalTime.ofSecondOfDay(start),
                    LocalTime.ofSecondOfDay(start + durationSeconds));
            if (!IntervalConflictDetector.hasConflict(candidate, blocked)) {
                candidates.add(new Candidate(candidate, Math.abs(start - requestedStart)));
            }
        }

        return candidates.stream()
                .sorted(Comparator.comparingInt(Candidate::distanceSeconds)
                        .thenComparing(candidate -> candidate.interval().start()))
                .limit(spec.maxResults())
                .map(Candidate::interval)
                .toList();
    }

    private record Candidate(TimeInterval interval, int distanceSeconds) {
    }
}