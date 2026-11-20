package com.campus.scheduling.common.enums;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class BookingStatusTest {

    @Test
    void onlyConfirmedBookingsBlockASlot() {
        assertThat(BookingStatus.blockingStatuses()).containsExactly(BookingStatus.CONFIRMED);
        assertThat(BookingStatus.CONFIRMED.blocksSlot()).isTrue();
        assertThat(BookingStatus.CANCELLED.blocksSlot()).isFalse();
        assertThat(BookingStatus.DISPLACED.blocksSlot()).isFalse();
    }

    @Test
    void confirmedBookingsCanBeCancelledOrDisplaced() {
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.CANCELLED)).isTrue();
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.DISPLACED)).isTrue();
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.CONFIRMED)).isFalse();
    }

    @Test
    void cancelledAndDisplacedAreTerminal() {
        for (BookingStatus terminal : new BookingStatus[] {BookingStatus.CANCELLED, BookingStatus.DISPLACED}) {
            assertThat(terminal.isTerminal()).isTrue();
            for (BookingStatus target : BookingStatus.values()) {
                assertThat(terminal.canTransitionTo(target)).as("%s -> %s", terminal, target).isFalse();
            }
        }
        assertThat(BookingStatus.CONFIRMED.isTerminal()).isFalse();
    }

    @Test
    void theBlockingSetCannotBeModified() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> BookingStatus.blockingStatuses().add(BookingStatus.CANCELLED))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}