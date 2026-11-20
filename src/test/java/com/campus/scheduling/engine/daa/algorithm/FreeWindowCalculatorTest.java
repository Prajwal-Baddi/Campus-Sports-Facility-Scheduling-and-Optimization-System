package com.campus.scheduling.engine.daa.algorithm;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.engine.daa.model.TimeInterval;
import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.t;

class FreeWindowCalculatorTest {

    private static List<TimeInterval> free(List<TimeInterval> blocked) {
        return FreeWindowCalculator.freeWindows(t("06:00"), t("21:00"), blocked);
    }

    @Test
    void wholeDayIsFreeWithoutBlockedTime() {
        assertThat(free(List.of())).containsExactly(iv("06:00", "21:00"));
    }

    @Test
    void aBookingInTheMiddleSplitsTheDay() {
        assertThat(free(List.of(iv("08:00", "09:00"))))
                .containsExactly(iv("06:00", "08:00"), iv("09:00", "21:00"));
    }

    @Test
    void adjacentBookingsLeaveNoWindowBetweenThem() {
        assertThat(free(List.of(iv("08:00", "09:00"), iv("09:00", "10:00"))))
                .containsExactly(iv("06:00", "08:00"), iv("10:00", "21:00"));
    }

    @Test
    void overlappingBlockedIntervalsAreMerged() {
        assertThat(free(List.of(iv("09:00", "11:00"), iv("08:00", "10:00"))))
                .containsExactly(iv("06:00", "08:00"), iv("11:00", "21:00"));
    }

    @Test
    void blockedIntervalsAreClippedToTheOperatingWindow() {
        assertThat(free(List.of(iv("05:00", "07:00"), iv("20:00", "23:00"))))
                .containsExactly(iv("07:00", "20:00"));
    }

    @Test
    void blockedIntervalEndingAtEndOfDayIsHandled() {
        assertThat(free(List.of(new TimeInterval(t("18:00"), LocalTime.MAX))))
                .containsExactly(iv("06:00", "18:00"));
    }

    @Test
    void fullyBlockedDayHasNoFreeWindows() {
        assertThat(free(List.of(iv("05:00", "22:00")))).isEmpty();
    }

    @Test
    void blockedTimeEntirelyOutsideTheWindowChangesNothing() {
        assertThat(free(List.of(iv("01:00", "05:00")))).containsExactly(iv("06:00", "21:00"));
    }

    @Test
    void rejectsAnInvalidOperatingWindow() {
        assertThatThrownBy(() -> FreeWindowCalculator.freeWindows(t("21:00"), t("06:00"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}