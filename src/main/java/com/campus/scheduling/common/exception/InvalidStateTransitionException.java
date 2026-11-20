package com.campus.scheduling.common.exception;

import com.campus.scheduling.common.enums.BookingStatus;

/**
 * Thrown when a booking status change is not allowed by
 * {@link BookingStatus#canTransitionTo(BookingStatus)}. Maps to HTTP 409.
 */
public class InvalidStateTransitionException extends ApiException {

    public InvalidStateTransitionException(BookingStatus from, BookingStatus to) {
        super(ErrorCode.INVALID_STATE_TRANSITION,
                "A booking with status " + from + " cannot be changed to " + to + ".");
    }

    public InvalidStateTransitionException(String message) {
        super(ErrorCode.INVALID_STATE_TRANSITION, message);
    }
}