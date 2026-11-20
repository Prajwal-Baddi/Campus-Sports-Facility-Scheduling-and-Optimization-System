package com.campus.scheduling.engine.wt.dto;

import java.time.LocalDateTime;

import com.campus.scheduling.common.validation.StartBeforeEnd;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A maintenance window {@code [startDateTime, endDateTime)} in campus-local time,
 * for example {@code "2026-11-02T08:00:00"}.
 */
@StartBeforeEnd(start = "startDateTime", end = "endDateTime",
        message = "Maintenance start must be before its end.")
public record CreateMaintenanceRequest(
        @NotNull LocalDateTime startDateTime,
        @NotNull LocalDateTime endDateTime,
        @NotBlank @Size(max = 500) String reason) {
}