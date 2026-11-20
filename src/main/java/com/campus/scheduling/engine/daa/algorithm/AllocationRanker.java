package com.campus.scheduling.engine.daa.algorithm;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import com.campus.scheduling.engine.daa.dto.AlternativeOption;
import com.campus.scheduling.engine.daa.model.AlternativeCandidate;

/**
 * E2 alternative ranking. Pure function of its inputs; ties are broken deterministically by
 * absolute time shift, start time, then facility id.
 */
public final class AllocationRanker {

    /** Cost per minute of difference between the alternative start and the requested start. */
    public static final double TIME_SHIFT_COST_PER_MINUTE = 1.0;
    /** Fixed cost of moving to a different facility (equivalent to a one-hour time shift). */
    public static final double DIFFERENT_FACILITY_PENALTY = 60.0;
    /** Extra cost when the different facility is also at a different location. */
    public static final double DIFFERENT_LOCATION_PENALTY = 15.0;
    /** Maximum cost for wasted capacity (a facility with far more seats than needed). */
    public static final double CAPACITY_WASTE_MAX_PENALTY = 30.0;

    private static final Comparator<Scored> ORDER = Comparator
            .comparingDouble(Scored::score)
            .thenComparingInt(scored -> Math.abs(scored.shiftMinutes()))
            .thenComparing(scored -> scored.candidate().interval().start())
            .thenComparing(scored -> scored.candidate().facilityId());

    private AllocationRanker() {
    }

    /**
     * What the user originally asked for.
     *
     * @param requestedFacilityId original facility
     * @param requestedLocation   location of the original facility
     * @param date                requested date
     * @param requestedStart      requested start time
     * @param participants        number of participants
     */
    public record Context(Long requestedFacilityId, String requestedLocation, LocalDate date,
                          LocalTime requestedStart, int participants) {
    }

    /**
     * @param limit maximum number of options returned
     * @return the best options, best first, with 1-based ranks
     */
    public static List<AlternativeOption> rank(Context context, Collection<AlternativeCandidate> candidates,
                                               int limit) {
        List<Scored> best = candidates.stream()
                .map(candidate -> score(context, candidate))
                .sorted(ORDER)
                .limit(Math.max(limit, 0))
                .toList();

        List<AlternativeOption> options = new ArrayList<>(best.size());
        for (int i = 0; i < best.size(); i++) {
            Scored scored = best.get(i);
            AlternativeCandidate c = scored.candidate();
            options.add(new AlternativeOption(i + 1, c.facilityId(), c.facilityName(), c.location(),
                    c.capacity(), c.restrictions(), context.date(),
                    c.interval().start(), c.interval().end(),
                    scored.sameFacility(), scored.shiftMinutes(), scored.score()));
        }
        return List.copyOf(options);
    }

    private static Scored score(Context context, AlternativeCandidate candidate) {
        boolean sameFacility = Objects.equals(context.requestedFacilityId(), candidate.facilityId());
        int shift = (int) Duration.between(context.requestedStart(), candidate.interval().start()).toMinutes();

        double cost = Math.abs(shift) * TIME_SHIFT_COST_PER_MINUTE;
        if (!sameFacility) {
            cost += DIFFERENT_FACILITY_PENALTY;
            if (!candidate.location().equalsIgnoreCase(context.requestedLocation())) {
                cost += DIFFERENT_LOCATION_PENALTY;
            }
        }
        int spareSeats = Math.max(0, candidate.capacity() - context.participants());
        cost += (spareSeats / (double) Math.max(1, candidate.capacity())) * CAPACITY_WASTE_MAX_PENALTY;

        double rounded = Math.round(cost * 100.0) / 100.0;
        return new Scored(candidate, shift, sameFacility, rounded);
    }

    private record Scored(AlternativeCandidate candidate, int shiftMinutes, boolean sameFacility, double score) {
    }
}