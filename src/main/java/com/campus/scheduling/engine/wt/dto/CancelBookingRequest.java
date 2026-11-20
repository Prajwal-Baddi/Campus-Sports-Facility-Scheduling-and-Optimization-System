package com.campus.scheduling.engine.wt.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional explanation for a cancellation. The request body may be omitted entirely.
 */
public record CancelBookingRequest(@Size(max = 500) String reason) {
}