package com.campus.scheduling.engine.os.service;

import java.util.List;

/**
 * Result of {@link BookingWorkflowService#createBooking}.
 *
 * @param booking             the newly created, confirmed booking
 * @param displacedBookingIds bookings displaced by an approved priority override; empty otherwise
 */
public record BookingWorkflowResult(BookingView booking, List<Long> displacedBookingIds) {

    public BookingWorkflowResult {
        displacedBookingIds = List.copyOf(displacedBookingIds);
    }
}