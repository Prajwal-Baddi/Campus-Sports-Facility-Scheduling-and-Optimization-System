package com.campus.scheduling.engine.dbms.query;

import com.campus.scheduling.common.enums.BookingStatus;

/**
 * Number of bookings with a given status within a date range.
 */
public record BookingStatusCount(BookingStatus status, Long bookingCount) {
}