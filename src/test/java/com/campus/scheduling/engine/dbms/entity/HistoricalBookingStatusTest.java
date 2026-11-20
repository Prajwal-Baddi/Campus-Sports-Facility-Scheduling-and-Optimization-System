package com.campus.scheduling.engine.dbms.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.InvalidStateTransitionException;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.booking;
import static com.campus.scheduling.support.TestData.facility;
import static com.campus.scheduling.support.TestData.t;
import static com.campus.scheduling.support.TestData.user;

class HistoricalBookingStatusTest {

    private static final Facility COURT =
            facility(1, "Badminton Court 1", SportType.BADMINTON, "Hall", 6, "06:00", "22:00");

    private static Booking newBooking() {
        return booking(10, user(5, Role.STUDENT), COURT, TOMORROW, "10:00", "11:00", BookingCategory.STUDENT, 10);
    }

    @Test
    void historicalStatusesDoNotBlockSlotsAndAreTerminal() {
        for (BookingStatus status : new BookingStatus[] {BookingStatus.COMPLETED, BookingStatus.NO_SHOW}) {
            assertThat(status.blocksSlot()).isFalse();
            assertThat(status.isTerminal()).isTrue();
            for (BookingStatus target : BookingStatus.values()) {
                assertThat(status.canTransitionTo(target)).as("%s -> %s", status, target).isFalse();
            }
        }
        assertThat(BookingStatus.blockingStatuses()).containsExactly(BookingStatus.CONFIRMED);
    }

    @Test
    void confirmedBookingsCanBecomeCompletedOrNoShow() {
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.COMPLETED)).isTrue();
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.NO_SHOW)).isTrue();
    }

    @Test
    void completingReleasesTheSlotKey() {
        Booking booking = newBooking();

        booking.complete(null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(booking.getActiveSlotStart()).isNull();
        assertThat(booking.getStatusReason()).isNull();
    }

    @Test
    void markingANoShowStoresTheNoteAndReleasesTheSlotKey() {
        Booking booking = newBooking();

        booking.markNoShow("Did not arrive");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.NO_SHOW);
        assertThat(booking.getActiveSlotStart()).isNull();
        assertThat(booking.getStatusReason()).isEqualTo("Did not arrive");
    }

    @Test
    void aHistoricalBookingCannotBeCancelledRescheduledOrChangedAgain() {
        Booking booking = newBooking();
        booking.complete(null);

        assertThatThrownBy(() -> booking.cancel("late")).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> booking.displace("late")).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> booking.markNoShow(null)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> booking.reschedule(TOMORROW, t("12:00"), t("13:00")))
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}