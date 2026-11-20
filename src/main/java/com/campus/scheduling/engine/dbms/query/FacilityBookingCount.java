package com.campus.scheduling.engine.dbms.query;

/**
 * Number of confirmed bookings per facility within a date range.
 */
public record FacilityBookingCount(Long facilityId, String facilityName, Long bookingCount) {
}