package com.campus.scheduling.engine.os.service;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.Role;

/**
 * @param bookingId    booking to move
 * @param actorId      authenticated user performing the change
 * @param actorRole    role of that user
 * @param newDate      new booking date
 * @param newStartTime new start (inclusive)
 * @param newEndTime   new end (exclusive)
 * @param reason       optional explanation (at most 500 characters)
 */
public record RescheduleBookingCommand(
        Long bookingId,
        Long actorId,
        Role actorRole,
        LocalDate newDate,
        LocalTime newStartTime,
        LocalTime newEndTime,
        String reason) {
}