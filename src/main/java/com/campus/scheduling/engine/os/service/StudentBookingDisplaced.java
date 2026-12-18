package com.campus.scheduling.engine.os.service;

import java.time.LocalDate;
import java.time.LocalTime;

/** Snapshot of a displaced student booking for notification after commit. */
public record StudentBookingDisplaced(Long bookingId, String recipientEmail, String facilityName,
                                      LocalDate date, LocalTime startTime, LocalTime endTime) {
}
