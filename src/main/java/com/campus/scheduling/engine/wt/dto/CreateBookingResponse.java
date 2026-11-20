package com.campus.scheduling.engine.wt.dto;

import java.util.List;

import com.campus.scheduling.engine.os.service.BookingWorkflowResult;

/**
 * Result of creating a booking.
 *
 * @param booking             the new confirmed booking
 * @param displacedBookingIds bookings displaced by an approved priority override; empty otherwise
 */
public record CreateBookingResponse(BookingResponse booking, List<Long> displacedBookingIds) {

    public CreateBookingResponse {
        displacedBookingIds = List.copyOf(displacedBookingIds);
    }

    public static CreateBookingResponse from(BookingWorkflowResult result) {
        return new CreateBookingResponse(BookingResponse.from(result.booking()), result.displacedBookingIds());
    }
}