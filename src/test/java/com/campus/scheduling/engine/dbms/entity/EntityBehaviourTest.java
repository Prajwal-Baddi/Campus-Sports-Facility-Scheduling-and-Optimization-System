package com.campus.scheduling.engine.dbms.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.InvalidStateTransitionException;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.booking;
import static com.campus.scheduling.support.TestData.facility;
import static com.campus.scheduling.support.TestData.t;
import static com.campus.scheduling.support.TestData.user;

class EntityBehaviourTest {

    private static final Facility COURT =
            facility(1, "Badminton Court 1", SportType.BADMINTON, "Hall", 6, "06:00", "22:00");

    private static Booking newBooking() {
        return booking(10, user(5, Role.STUDENT), COURT, TOMORROW, "10:00", "11:00", BookingCategory.STUDENT, 10);
    }

    @Nested
    class BookingRules {

        @Test
        void aNewBookingIsConfirmedAndHoldsItsSlotKey() {
            Booking booking = newBooking();

            assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(booking.getActiveSlotStart()).isEqualTo(t("10:00"));
            assertThat(booking.durationMinutes()).isEqualTo(60);
            assertThat(booking.startDateTime()).isEqualTo(TOMORROW.atTime(10, 0));
            assertThat(booking.endDateTime()).isEqualTo(TOMORROW.atTime(11, 0));
        }

        @Test
        void cancellingReleasesTheSlotKeyAndStoresTheReason() {
            Booking booking = newBooking();

            booking.cancel("Plans changed");

            assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(booking.getActiveSlotStart()).isNull();
            assertThat(booking.getStatusReason()).isEqualTo("Plans changed");
        }

        @Test
        void displacingReleasesTheSlotKey() {
            Booking booking = newBooking();

            booking.displace("Displaced by a priority override: campus event");

            assertThat(booking.getStatus()).isEqualTo(BookingStatus.DISPLACED);
            assertThat(booking.getActiveSlotStart()).isNull();
        }

        @Test
        void aBookingCannotBeCancelledOrDisplacedTwice() {
            Booking booking = newBooking();
            booking.cancel(null);

            assertThatThrownBy(() -> booking.cancel(null)).isInstanceOf(InvalidStateTransitionException.class);
            assertThatThrownBy(() -> booking.displace("again")).isInstanceOf(InvalidStateTransitionException.class);
        }

        @Test
        void reschedulingMovesTheBookingAndTheSlotKey() {
            Booking booking = newBooking();
            LocalDate newDate = TOMORROW.plusDays(1);

            booking.reschedule(newDate, t("14:00"), t("15:30"));

            assertThat(booking.getBookingDate()).isEqualTo(newDate);
            assertThat(booking.getStartTime()).isEqualTo(t("14:00"));
            assertThat(booking.getEndTime()).isEqualTo(t("15:30"));
            assertThat(booking.getActiveSlotStart()).isEqualTo(t("14:00"));
            assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        }

        @Test
        void reschedulingRejectsInvalidTimes() {
            Booking booking = newBooking();

            assertThatThrownBy(() -> booking.reschedule(TOMORROW, t("12:00"), t("11:00")))
                    .isInstanceOf(InvalidRequestException.class);
            assertThatThrownBy(() -> booking.reschedule(null, t("12:00"), t("13:00")))
                    .isInstanceOf(InvalidRequestException.class);
            assertThat(booking.getStartTime()).isEqualTo(t("10:00"));
        }

        @Test
        void onlyConfirmedBookingsCanBeRescheduled() {
            Booking booking = newBooking();
            booking.cancel(null);

            assertThatThrownBy(() -> booking.reschedule(TOMORROW, t("12:00"), t("13:00")))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }

    @Nested
    class FacilityRules {

        @Test
        void operatingHoursAreHalfOpen() {
            assertThat(COURT.isOpenDuring(t("06:00"), t("22:00"))).isTrue();
            assertThat(COURT.isOpenDuring(t("10:00"), t("11:00"))).isTrue();
            assertThat(COURT.isOpenDuring(t("05:30"), t("06:30"))).isFalse();
            assertThat(COURT.isOpenDuring(t("21:30"), t("22:30"))).isFalse();
        }

        @Test
        void capacityLimitsParticipants() {
            assertThat(COURT.canHost(6)).isTrue();
            assertThat(COURT.canHost(1)).isTrue();
            assertThat(COURT.canHost(7)).isFalse();
            assertThat(COURT.canHost(0)).isFalse();
        }

        @Test
        void theOperatingWindowMustHaveOpeningBeforeClosing() {
            Facility backwards = facility(2, "Backwards", SportType.CRICKET, "Ground", 10, "20:00", "08:00");

            assertThat(backwards.isOperatingWindowValid()).isFalse();
            assertThat(COURT.isOperatingWindowValid()).isTrue();
        }
    }

    @Nested
    class MaintenanceRules {

        private final MaintenancePeriod period = new MaintenancePeriod(COURT,
                LocalDateTime.of(2026, 11, 3, 8, 0), LocalDateTime.of(2026, 11, 3, 12, 0), "Resurfacing");

        @Test
        void overlapsABookingInsideTheWindow() {
            assertThat(period.overlapsBooking(TOMORROW, t("10:00"), t("11:00"))).isTrue();
            assertThat(period.overlapsBooking(TOMORROW, t("07:30"), t("08:30"))).isTrue();
            assertThat(period.overlapsBooking(TOMORROW, t("11:30"), t("12:30"))).isTrue();
        }

        @Test
        void adjacentBookingsDoNotOverlap() {
            assertThat(period.overlapsBooking(TOMORROW, t("07:00"), t("08:00"))).isFalse();
            assertThat(period.overlapsBooking(TOMORROW, t("12:00"), t("13:00"))).isFalse();
        }

        @Test
        void doesNotOverlapOtherDates() {
            assertThat(period.overlapsBooking(TOMORROW.plusDays(1), t("10:00"), t("11:00"))).isFalse();
        }

        @Test
        void aPeriodMustStartBeforeItEnds() {
            MaintenancePeriod inverted = new MaintenancePeriod(COURT,
                    LocalDateTime.of(2026, 11, 3, 12, 0), LocalDateTime.of(2026, 11, 3, 8, 0), "Oops");

            assertThat(inverted.isPeriodValid()).isFalse();
            assertThat(period.isPeriodValid()).isTrue();
        }
    }

    @Nested
    class UserRules {

        @Test
        void emailsAreTrimmedAndLowerCased() {
            assertThat(User.normalizeEmail("  Alice@Campus.EDU ")).isEqualTo("alice@campus.edu");
            assertThat(User.normalizeEmail(null)).isNull();
            assertThat(new User("Alice", " Alice@Campus.EDU ", "{noop}x", Role.STUDENT).getEmail())
                    .isEqualTo("alice@campus.edu");
        }

        @Test
        void theToStringNeverContainsThePasswordHash() {
            User user = new User("Alice", "alice@campus.edu", "super-secret-hash", Role.STUDENT);

            assertThat(user.toString()).doesNotContain("super-secret-hash");
        }
    }
}