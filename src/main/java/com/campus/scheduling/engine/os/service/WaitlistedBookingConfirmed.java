package com.campus.scheduling.engine.os.service;

import java.time.LocalDate;
import java.time.LocalTime;

/** Snapshot of a promoted booking for notification after commit. */
public record WaitlistedBookingConfirmed(Long bookingId, String recipientEmail, String facilityName,
                                         LocalDate date, LocalTime startTime, LocalTime endTime) {
}
