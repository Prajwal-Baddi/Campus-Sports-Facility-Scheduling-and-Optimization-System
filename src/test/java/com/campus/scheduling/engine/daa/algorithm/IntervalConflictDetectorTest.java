package com.campus.scheduling.engine.daa.algorithm;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.t;

class IntervalConflictDetectorTest {

    private static BookingSlot slot(long facilityId, long bookingId, String start, String end) {
        return new BookingSlot(facilityId, bookingId, t(start), t(end), BookingCategory.STUDENT, 10);
    }

    @Test
    void adjacentIntervalsDoNotConflict() {
        assertThat(IntervalConflictDetector.overlaps(t("10:00"), t("11:00"), t("11:00"), t("12:00"))).isFalse();
        assertThat(IntervalConflictDetector.overlaps(t("11:00"), t("12:00"), t("10:00"), t("11:00"))).isFalse();
    }

    @Test
    void partialOverlapConflictsInBothDirections() {
        assertThat(IntervalConflictDetector.overlaps(t("10:00"), t("11:00"), t("10:30"), t("11:30"))).isTrue();
        assertThat(IntervalConflictDetector.overlaps(t("10:30"), t("11:30"), t("10:00"), t("11:00"))).isTrue();
    }

    @Test
    void containedAndIdenticalIntervalsConflict() {
        assertThat(IntervalConflictDetector.overlaps(iv("10:00", "12:00"), iv("10:30", "11:00"))).isTrue();
        assertThat(IntervalConflictDetector.overlaps(iv("10:30", "11:00"), iv("10:00", "12:00"))).isTrue();
        assertThat(IntervalConflictDetector.overlaps(iv("10:00", "11:00"), iv("10:00", "11:00"))).isTrue();
    }

    @Test
    void disjointIntervalsDoNotConflict() {
        assertThat(IntervalConflictDetector.overlaps(iv("08:00", "09:00"), iv("10:00", "11:00"))).isFalse();
    }

    @Test
    void hasConflictChecksEveryBlockedInterval() {
        List<com.campus.scheduling.engine.daa.model.TimeInterval> blocked =
                List.of(iv("08:00", "09:00"), iv("12:00", "13:00"));
        assertThat(IntervalConflictDetector.hasConflict(iv("12:30", "13:30"), blocked)).isTrue();
        assertThat(IntervalConflictDetector.hasConflict(iv("09:00", "12:00"), blocked)).isFalse();
        assertThat(IntervalConflictDetector.hasConflict(iv("09:00", "12:00"), List.of())).isFalse();
    }

    @Test
    void findConflictingSlotsIgnoresOtherFacilities() {
        List<BookingSlot> slots = List.of(slot(1, 100, "10:00", "11:00"), slot(2, 200, "10:00", "11:00"));

        List<BookingSlot> conflicts =
                IntervalConflictDetector.findConflictingSlots(1L, iv("10:30", "11:30"), slots, null);

        assertThat(conflicts).extracting(BookingSlot::bookingId).containsExactly(100L);
    }

    @Test
    void findConflictingSlotsExcludesTheBookingBeingRescheduled() {
        List<BookingSlot> slots = List.of(slot(1, 100, "10:00", "11:00"), slot(1, 101, "11:00", "12:00"));

        assertThat(IntervalConflictDetector.findConflictingSlots(1L, iv("10:30", "11:30"), slots, 100L))
                .extracting(BookingSlot::bookingId).containsExactly(101L);
        assertThat(IntervalConflictDetector.hasConflictingSlot(1L, iv("10:00", "11:00"), slots, 100L)).isFalse();
        assertThat(IntervalConflictDetector.hasConflictingSlot(1L, iv("10:00", "11:00"), slots, null)).isTrue();
    }

    @Test
    void adjacentBookingsDoNotBlockASlot() {
        List<BookingSlot> slots = List.of(slot(1, 100, "09:00", "10:00"), slot(1, 101, "11:00", "12:00"));

        assertThat(IntervalConflictDetector.hasConflictingSlot(1L, iv("10:00", "11:00"), slots, null)).isFalse();
    }
}