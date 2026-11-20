
package com.campus.scheduling.engine.dbms.query;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.exception.InvalidRequestException;

class AuditLogSearchCriteriaTest {

    @Test
    void rejectsReversedTimeRange() {
        assertThrows(InvalidRequestException.class, () ->
                new AuditLogSearchCriteria(
                        null, null, null, null,
                        Instant.parse("2026-11-10T12:00:00Z"),
                        Instant.parse("2026-11-10T11:00:00Z")));
    }

    @Test
    void acceptsEqualTimeBoundaries() {
        assertDoesNotThrow(() ->
                new AuditLogSearchCriteria(
                        null, null, null, null,
                        Instant.parse("2026-11-10T12:00:00Z"),
                        Instant.parse("2026-11-10T12:00:00Z")));
    }

    @Test
    void acceptsOnlyStartTime() {
        assertDoesNotThrow(() ->
                new AuditLogSearchCriteria(
                        null, null, null, null,
                        Instant.parse("2026-11-10T12:00:00Z"), null));
    }

    @Test
    void acceptsOnlyEndTime() {
        assertDoesNotThrow(() ->
                new AuditLogSearchCriteria(
                        null, null, null, null,
                        null, Instant.parse("2026-11-10T12:00:00Z")));
    }

    @Test
    void acceptsBothTimesNull() {
        assertDoesNotThrow(AuditLogSearchCriteria::empty);
    }
}
