package com.campus.scheduling.common.enums;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle status of a booking.
 *
 * <ul>
 *   <li>{@link #CONFIRMED} — the booking holds its time slot.</li>
 *   <li>{@link #CANCELLED} — cancelled by its owner or an authorized admin; slot released.</li>
 *   <li>{@link #DISPLACED} — removed by an audited priority override; slot released.</li>
 *   <li>{@link #COMPLETED} — the booking took place (historical outcome).</li>
 *   <li>{@link #NO_SHOW} — the booking was not used (historical outcome).</li>
 * </ul>
 *
 * <p>Rescheduling changes the date/time of a {@code CONFIRMED} booking in place;
 * the change is recorded in the audit log rather than as a separate status.</p>
 */
public enum BookingStatus {
    CONFIRMED,
    WAITLISTED,
    CANCELLED,
    DISPLACED,
    COMPLETED,
    NO_SHOW;

    private static final Set<BookingStatus> BLOCKING =
            Collections.unmodifiableSet(EnumSet.of(CONFIRMED));

    /**
     * @return the statuses that occupy a time slot and therefore take part in conflict detection
     */
    public static Set<BookingStatus> blockingStatuses() {
        return BLOCKING;
    }

    public boolean blocksSlot() {
        return BLOCKING.contains(this);
    }

    public boolean isTerminal() {
        return this != CONFIRMED && this != WAITLISTED;
    }

    /**
     * @return true if a booking in this status may move to {@code target}
     */
    public boolean canTransitionTo(BookingStatus target) {
        return switch (this) {
            case CONFIRMED -> target == CANCELLED || target == DISPLACED
                    || target == COMPLETED || target == NO_SHOW;
            case WAITLISTED -> target == CONFIRMED || target == CANCELLED;
            case CANCELLED, DISPLACED, COMPLETED, NO_SHOW -> false;
        };
    }
}