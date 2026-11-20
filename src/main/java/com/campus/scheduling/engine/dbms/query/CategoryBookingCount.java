package com.campus.scheduling.engine.dbms.query;

import com.campus.scheduling.common.enums.BookingCategory;

/**
 * Number of confirmed bookings per category within a date range.
 */
public record CategoryBookingCount(BookingCategory category, Long bookingCount) {
}