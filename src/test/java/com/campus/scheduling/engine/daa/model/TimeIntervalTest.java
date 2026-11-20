package com.campus.scheduling.engine.daa.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.t;

class TimeIntervalTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 2);

    @Test
    void rejectsEmptyOrInvertedIntervals() {
        assertThatThrownBy(() -> new TimeInterval(t("10:00"), t("10:00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeInterval(t("11:00"), t("10:00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void computesDuration() {
        assertThat(iv("10:00", "11:30").durationMinutes()).isEqualTo(90);
        assertThat(iv("10:00", "11:30").durationSeconds()).isEqualTo(5400);
    }

    @Test
    void containsMeansFullyInside() {
        assertThat(iv("08:00", "12:00").contains(iv("08:00", "12:00"))).isTrue();
        assertThat(iv("08:00", "12:00").contains(iv("09:00", "10:00"))).isTrue();
        assertThat(iv("08:00", "12:00").contains(iv("07:30", "10:00"))).isFalse();
        assertThat(iv("08:00", "12:00").contains(iv("11:00", "12:30"))).isFalse();
    }

    @Test
    void clipKeepsAWindowInsideTheDay() {
        assertThat(TimeInterval.clipToDay(DAY.atTime(8, 0), DAY.atTime(10, 0), DAY))
                .contains(iv("08:00", "10:00"));
    }

    @Test
    void clipStartsAtMidnightForAWindowBeginningEarlier() {
        assertThat(TimeInterval.clipToDay(DAY.minusDays(1).atTime(22, 0), DAY.atTime(6, 0), DAY))
                .contains(new TimeInterval(LocalTime.MIN, t("06:00")));
    }

    @Test
    void clipEndsAtEndOfDayForAWindowContinuingLater() {
        assertThat(TimeInterval.clipToDay(DAY.atTime(22, 0), DAY.plusDays(1).atTime(6, 0), DAY))
                .contains(new TimeInterval(t("22:00"), LocalTime.MAX));
    }

    @Test
    void clipCoversTheWholeDayForAWindowSpanningIt() {
        assertThat(TimeInterval.clipToDay(DAY.minusDays(1).atTime(10, 0), DAY.plusDays(1).atTime(10, 0), DAY))
                .contains(new TimeInterval(LocalTime.MIN, LocalTime.MAX));
    }

    @Test
    void clipIsEmptyWhenTheWindowOnlyTouchesTheDayBoundary() {
        LocalDateTime midnight = DAY.atStartOfDay();
        assertThat(TimeInterval.clipToDay(midnight.minusHours(5), midnight, DAY)).isEmpty();
        assertThat(TimeInterval.clipToDay(DAY.plusDays(1).atStartOfDay(), DAY.plusDays(1).atTime(5, 0), DAY))
                .isEmpty();
    }
}