package com.campus.scheduling.engine.wt.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;

/**
 * A scheduled maintenance window.
 *
 * @param overlappingConfirmedBookingIds confirmed bookings that already overlap the window and need
 *                                       follow-up (cancel them through the booking endpoints)
 * @param overlapListComplete            false if more than the listed bookings may overlap
 */
public record MaintenanceResponse(
        Long id,
        Long facilityId,
        LocalDateTime startDateTime,
        LocalDateTime endDateTime,
        String reason,
        Instant createdAt,
        List<Long> overlappingConfirmedBookingIds,
        boolean overlapListComplete) {

    public MaintenanceResponse {
        overlappingConfirmedBookingIds = List.copyOf(overlappingConfirmedBookingIds);
    }

    public static MaintenanceResponse from(MaintenancePeriod period, List<Long> overlappingBookingIds,
                                           boolean overlapListComplete) {
        return new MaintenanceResponse(period.getId(), period.getFacility().getId(), period.getStartDateTime(),
                period.getEndDateTime(), period.getReason(), period.getCreatedAt(),
                overlappingBookingIds, overlapListComplete);
    }
}