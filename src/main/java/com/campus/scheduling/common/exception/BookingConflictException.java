package com.campus.scheduling.common.exception;

/**
 * Thrown when a requested time slot overlaps an existing blocking booking
 * and no authorized override applies. Maps to HTTP 409.
 */
public class BookingConflictException extends ApiException {

    public BookingConflictException() {
        super(ErrorCode.BOOKING_CONFLICT, null);
    }

    public BookingConflictException(String message) {
        super(ErrorCode.BOOKING_CONFLICT, message);
    }
}