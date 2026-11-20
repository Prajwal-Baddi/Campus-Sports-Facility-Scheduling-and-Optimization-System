package com.campus.scheduling.dataset;

import java.time.LocalDate;
import java.time.LocalTime;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.SportType;

/**
 * A validated dataset record.
 *
 * @param recordNumber position in the file (the header is record 1)
 * @param bookingId    {@code booking_id} of the dataset
 * @param status       {@code CANCELLED}, {@code COMPLETED} or {@code NO_SHOW}
 * @param resourceCode {@code resource_id} (informational, may be empty)
 * @param marker       value of the unnamed marker column, or {@code null}
 */
public record DatasetRow(
        long recordNumber,
        long bookingId,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        SportType sport,
        BookingCategory category,
        BookingStatus status,
        int players,
        String resourceName,
        String resourceCode,
        String marker) {

    /**
     * Deterministic booking purpose; it doubles as the key that makes re-imports idempotent.
     */
    public String purpose() {
        return "Dataset booking #" + bookingId + (marker == null ? "" : " (" + marker + ")");
    }
}