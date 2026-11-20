package com.campus.scheduling.engine.daa.algorithm;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.engine.daa.dto.AlternativeOption;
import com.campus.scheduling.engine.daa.model.AlternativeCandidate;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.t;

class AllocationRankerTest {

    /** Requested: facility 1 at location "Hall", 10:00, ten participants. */
    private static final AllocationRanker.Context CONTEXT =
            new AllocationRanker.Context(1L, "Hall", TOMORROW, t("10:00"), 10);

    private static AlternativeCandidate candidate(long facilityId, String location, int capacity,
                                                  String start, String end) {
        return new AlternativeCandidate(facilityId, "Facility " + facilityId, location, capacity, null,
                iv(start, end));
    }

    private static AlternativeOption best(AlternativeCandidate candidate) {
        return AllocationRanker.rank(CONTEXT, List.of(candidate), 1).get(0);
    }

    @Test
    void sameFacilityCostIsTheAbsoluteTimeShiftInMinutes() {
        AlternativeOption option = best(candidate(1, "Hall", 10, "10:30", "11:30"));

        assertThat(option.score()).isCloseTo(30.0, within(0.001));
        assertThat(option.sameFacility()).isTrue();
        assertThat(option.startShiftMinutes()).isEqualTo(30);
    }

    @Test
    void earlierStartsHaveNegativeShiftButPositiveCost() {
        AlternativeOption option = best(candidate(1, "Hall", 10, "09:30", "10:30"));

        assertThat(option.startShiftMinutes()).isEqualTo(-30);
        assertThat(option.score()).isCloseTo(30.0, within(0.001));
    }

    @Test
    void anotherFacilityAtTheSameLocationAddsTheFacilityPenalty() {
        AlternativeOption option = best(candidate(2, "Hall", 10, "10:00", "11:00"));

        assertThat(option.score()).isCloseTo(AllocationRanker.DIFFERENT_FACILITY_PENALTY, within(0.001));
        assertThat(option.sameFacility()).isFalse();
    }

    @Test
    void locationComparisonIgnoresCase() {
        AlternativeOption option = best(candidate(2, "hall", 10, "10:00", "11:00"));

        assertThat(option.score()).isCloseTo(60.0, within(0.001));
    }

    @Test
    void anotherLocationAddsTheLocationPenaltyToo() {
        AlternativeOption option = best(candidate(2, "Gym", 10, "10:00", "11:00"));

        assertThat(option.score()).isCloseTo(75.0, within(0.001));
    }

    @Test
    void unusedCapacityAddsAProportionalPenalty() {
        // 20 seats for 10 participants: half the seats are spare, so half of the maximum penalty.
        AlternativeOption option = best(candidate(1, "Hall", 20, "10:00", "11:00"));

        assertThat(option.score()).isCloseTo(AllocationRanker.CAPACITY_WASTE_MAX_PENALTY / 2, within(0.001));
    }

    @Test
    void lowerCostRanksFirstAndRanksAreOneBased() {
        List<AlternativeOption> ranked = AllocationRanker.rank(CONTEXT, List.of(
                candidate(2, "Gym", 10, "10:00", "11:00"),      // 75
                candidate(1, "Hall", 10, "10:30", "11:30"),     // 30
                candidate(3, "Hall", 10, "10:00", "11:00")),    // 60
                5);

        assertThat(ranked).extracting(AlternativeOption::facilityId).containsExactly(1L, 3L, 2L);
        assertThat(ranked).extracting(AlternativeOption::rank).containsExactly(1, 2, 3);
        assertThat(ranked).allSatisfy(option -> assertThat(option.date()).isEqualTo(TOMORROW));
    }

    @Test
    void equalScoresAreBrokenByTheSmallerTimeShift() {
        List<AlternativeOption> ranked = AllocationRanker.rank(CONTEXT, List.of(
                candidate(1, "Hall", 10, "11:00", "12:00"),     // 60, shift 60
                candidate(2, "Hall", 10, "10:00", "11:00")),    // 60, shift 0
                5);

        assertThat(ranked).extracting(AlternativeOption::facilityId).containsExactly(2L, 1L);
    }

    @Test
    void equalScoreAndShiftAreBrokenByTheEarlierStart() {
        List<AlternativeOption> ranked = AllocationRanker.rank(CONTEXT, List.of(
                candidate(1, "Hall", 10, "10:30", "11:30"),
                candidate(1, "Hall", 10, "09:30", "10:30")),
                5);

        assertThat(ranked).extracting(AlternativeOption::startTime).containsExactly(t("09:30"), t("10:30"));
    }

    @Test
    void respectsTheLimit() {
        List<AlternativeCandidate> candidates = List.of(
                candidate(1, "Hall", 10, "10:30", "11:30"),
                candidate(1, "Hall", 10, "11:00", "12:00"),
                candidate(1, "Hall", 10, "11:30", "12:30"));

        assertThat(AllocationRanker.rank(CONTEXT, candidates, 2)).hasSize(2);
        assertThat(AllocationRanker.rank(CONTEXT, candidates, 0)).isEmpty();
        assertThat(AllocationRanker.rank(CONTEXT, List.of(), 5)).isEmpty();
    }
}