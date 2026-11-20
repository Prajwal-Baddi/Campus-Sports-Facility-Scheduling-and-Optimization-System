
package com.campus.scheduling.engine.dbms.query;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.exception.InvalidRequestException;

class BookingSearchCriteriaTest {

    @Test
    void rejectsReversedDateRange() {
        assertThrows(InvalidRequestException.class, () ->
                new BookingSearchCriteria(
                        null, null, null, null, null,
                        LocalDate.of(2026, 11, 10),
                        LocalDate.of(2026, 11, 9)));
    }

    @Test
    void acceptsEqualDateBoundaries() {
        assertDoesNotThrow(() ->
                new BookingSearchCriteria(
                        null, null, null, null, null,
                        LocalDate.of(2026, 11, 10),
                        LocalDate.of(2026, 11, 10)));
    }

    @Test
    void acceptsOnlyStartDate() {
        assertDoesNotThrow(() ->
                new BookingSearchCriteria(
                        null, null, null, null, null,
                        LocalDate.of(2026, 11, 10), null));
    }

    @Test
    void acceptsOnlyEndDate() {
        assertDoesNotThrow(() ->
                new BookingSearchCriteria(
                        null, null, null, null, null,
                        null, LocalDate.of(2026, 11, 10)));
    }

    @Test
    void acceptsBothDatesNull() {
        assertDoesNotThrow(BookingSearchCriteria::empty);
    }
}
