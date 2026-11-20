package com.campus.scheduling.engine.os.service;

import com.campus.scheduling.common.enums.Role;

/**
 * @param bookingId booking to cancel
 * @param actorId   authenticated user performing the cancellation
 * @param actorRole role of that user
 * @param reason    optional explanation (at most 500 characters)
 */
public record CancelBookingCommand(Long bookingId, Long actorId, Role actorRole, String reason) {
}