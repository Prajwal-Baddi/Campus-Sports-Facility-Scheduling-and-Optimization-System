
package com.campus.scheduling.engine.dbms.query;

import java.time.LocalDate;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.InvalidRequestException;

/**
 * Optional booking filters. {@code fromDate} and {@code toDate} are both inclusive.
 */
public record BookingSearchCriteria(
        Long userId,
        Long facilityId,
        SportType sportType,
        BookingStatus status,
        BookingCategory category,
        LocalDate fromDate,
        LocalDate toDate) {

    public BookingSearchCriteria {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new InvalidRequestException(
                    "The booking start date must not be after the end date.");
        }
    }

    public static BookingSearchCriteria empty() {
        return new BookingSearchCriteria(null, null, null, null, null, null, null);
    }

    /**
     * Criteria restricted to one user's bookings, with optional status and date filters.
     */
    public static BookingSearchCriteria forUser(Long userId, BookingStatus status,
                                                LocalDate fromDate, LocalDate toDate) {
        return new BookingSearchCriteria(userId, null, null, status, null, fromDate, toDate);
    }
}
