package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.engine.daa.model.SlotSearchSpec;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.t;

class AlternativeSlotGeneratorTest {

    private static SlotSearchSpec spec(TimeInterval requested, LocalTime earliest, int radiusMinutes,
                                       int maxResults, boolean includeRequested) {
        return new SlotSearchSpec(requested, t("06:00"), t("21:00"), earliest, 30, radiusMinutes,
                maxResults, includeRequested);
    }

    @Test
    void returnsFreeSlotsClosestToTheRequestedStartFirst() {
        SlotSearchSpec spec = spec(iv("10:00", "11:00"), null, 120, 4, false);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of(iv("10:00", "11:00")));

        // 09:00 and 11:00 are adjacent to the blocked hour (distance 60); 08:30 and 11:30 follow (90).
        assertThat(result).extracting(TimeInterval::start)
                .containsExactly(t("09:00"), t("11:00"), t("08:30"), t("11:30"));
        assertThat(result).allSatisfy(slot -> assertThat(slot.durationMinutes()).isEqualTo(60));
    }

    @Test
    void canReturnTheRequestedSlotItselfWhenAskedAndFree() {
        SlotSearchSpec spec = spec(iv("10:00", "11:00"), null, 60, 3, true);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of());

        assertThat(result).extracting(TimeInterval::start)
                .containsExactly(t("10:00"), t("09:30"), t("10:30"));
    }

    @Test
    void skipsTheRequestedStartWhenNotIncluded() {
        SlotSearchSpec spec = spec(iv("10:00", "11:00"), null, 30, 5, false);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of());

        assertThat(result).extracting(TimeInterval::start).containsExactly(t("09:30"), t("10:30"));
    }

    @Test
    void respectsTheEarliestPermittedStart() {
        SlotSearchSpec spec = spec(iv("09:00", "10:00"), t("09:30"), 60, 5, false);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of());

        assertThat(result).extracting(TimeInterval::start).containsExactly(t("09:30"), t("10:00"));
    }

    @Test
    void neverExtendsPastClosingTime() {
        SlotSearchSpec spec = spec(iv("20:00", "21:00"), null, 180, 2, false);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of());

        assertThat(result).extracting(TimeInterval::start).containsExactly(t("19:30"), t("19:00"));
        assertThat(result).allSatisfy(slot -> assertThat(slot.end()).isBeforeOrEqualTo(t("21:00")));
    }

    @Test
    void candidatesFallOnTheGranularityGridEvenForAnOffGridRequest() {
        SlotSearchSpec spec = spec(iv("10:15", "11:15"), null, 30, 5, false);

        List<TimeInterval> result = AlternativeSlotGenerator.generate(spec, List.of());

        // Equal distance (15 minutes); the earlier start wins.
        assertThat(result).extracting(TimeInterval::start).containsExactly(t("10:00"), t("10:30"));
    }

    @Test
    void returnsNothingWhenEverythingIsBlocked() {
        SlotSearchSpec spec = spec(iv("10:00", "11:00"), null, 180, 5, true);

        assertThat(AlternativeSlotGenerator.generate(spec, List.of(iv("06:00", "21:00")))).isEmpty();
    }

    @Test
    void returnsNothingWhenTheDurationCannotFitTheOperatingWindow() {
        SlotSearchSpec spec = new SlotSearchSpec(iv("10:00", "13:00"), t("10:00"), t("12:00"), null,
                30, 60, 5, true);

        assertThat(AlternativeSlotGenerator.generate(spec, List.of())).isEmpty();
    }

    @Test
    void limitsTheNumberOfResults() {
        SlotSearchSpec spec = spec(iv("12:00", "13:00"), null, 180, 2, false);

        assertThat(AlternativeSlotGenerator.generate(spec, List.of())).hasSize(2);
    }

    @Test
    void rejectsInvalidSpecifications() {
        assertThatThrownBy(() -> new SlotSearchSpec(iv("10:00", "11:00"), t("21:00"), t("06:00"), null,
                30, 60, 3, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlotSearchSpec(iv("10:00", "11:00"), t("06:00"), t("21:00"), null,
                30, 60, 0, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlotSearchSpec(iv("10:00", "11:00"), t("06:00"), t("21:00"), null,
                0, 60, 3, false)).isInstanceOf(IllegalArgumentException.class);
    }
}