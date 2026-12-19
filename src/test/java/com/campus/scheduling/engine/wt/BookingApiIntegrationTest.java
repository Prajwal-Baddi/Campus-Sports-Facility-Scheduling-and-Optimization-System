
package com.campus.scheduling.engine.wt;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.FacilityUpdate;
import com.campus.scheduling.support.AbstractIntegrationTest;

class BookingApiIntegrationTest extends AbstractIntegrationTest {

    private User student;
    private String studentToken;
    private Facility court;

    @BeforeEach
    void setUp() {
        student = newUser(Role.STUDENT);
        studentToken = tokenFor(student);
        court = newFacility(SportType.BADMINTON, 10);
    }

    // ------------------------------------------------------------------ life cycle

    @Test
    void fullBookingLifecycle() throws Exception {
        User other = newUser(Role.STUDENT);
        String otherToken = tokenFor(other);
        String adminToken = tokenFor(newUser(Role.INSTITUTIONAL_ADMIN));
        LocalDate date = day(3);

        ResultActions created = postJson("/api/v1/bookings", studentToken,
                bookingBody(court, date, "10:00", "11:00", 4, BookingCategory.STUDENT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/bookings/")))
                .andExpect(jsonPath("$.data.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.booking.priorityWeight").value(10))
                .andExpect(jsonPath("$.data.displacedBookingIds").isEmpty());
        long id = read(created).at("/data/booking/id").asLong();

        // visibility: owner and admin see it, another student does not
        getJson("/api/v1/bookings/" + id, studentToken).andExpect(status().isOk());
        getJson("/api/v1/bookings/" + id, adminToken).andExpect(status().isOk());
        getJson("/api/v1/bookings/" + id, otherToken).andExpect(status().isNotFound());
        getJson("/api/v1/bookings/my", studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.id==" + id + ")]").isNotEmpty());

        // Occupied requests join the waitlist; adjacent slots can still be confirmed.
        postJson("/api/v1/bookings", otherToken, bookingBody(court, date, "10:00", "11:00", 4, BookingCategory.STUDENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("WAITLISTED"));
        postJson("/api/v1/bookings", otherToken, bookingBody(court, date, "10:30", "11:30", 4, BookingCategory.STUDENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("WAITLISTED"));
        long otherId = book(otherToken, court, date, "11:00", "12:00", 4, BookingCategory.STUDENT);

        // rescheduling
        String reschedule = "/api/v1/bookings/" + id + "/reschedule";
        patchJson(reschedule, studentToken, Map.of("newDate", date.toString(), "newStartTime", "14:00", "newEndTime", "15:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startTime", startsWith("14:00")));
        patchJson(reschedule, studentToken, Map.of("newDate", date.toString(), "newStartTime", "11:30", "newEndTime", "12:30"))
                .andExpect(status().isConflict());
        // a booking never conflicts with its own current slot
        patchJson(reschedule, studentToken, Map.of("newDate", date.toString(), "newStartTime", "14:30", "newEndTime", "15:30"))
                .andExpect(status().isOk());
        patchJson(reschedule, studentToken, Map.of("newDate", date.toString(), "newStartTime", "14:30", "newEndTime", "15:30"))
                .andExpect(status().isBadRequest());
        patchJson("/api/v1/bookings/" + id + "/reschedule", otherToken,
                Map.of("newDate", date.toString(), "newStartTime", "17:00", "newEndTime", "18:00"))
                .andExpect(status().isNotFound());

        // cancelling
        patchWithoutBody("/api/v1/bookings/" + id + "/cancel", otherToken).andExpect(status().isNotFound());
        patchJson("/api/v1/bookings/" + id + "/cancel", studentToken, Map.of("reason", "Plans changed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.statusReason").value("Plans changed"));
        patchWithoutBody("/api/v1/bookings/" + id + "/cancel", studentToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
        patchJson(reschedule, studentToken, Map.of("newDate", date.toString(), "newStartTime", "17:00", "newEndTime", "18:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // the released slot can be booked again
        book(otherToken, court, date, "14:30", "15:30", 4, BookingCategory.STUDENT);
        getJson("/api/v1/bookings/" + otherId, otherToken).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ validation and rules

    private void assertRejected(String token, Map<String, Object> body, int expectedStatus, String expectedCode)
            throws Exception {
        postJson("/api/v1/bookings", token, body)
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value(expectedCode));
    }

    @Test
    void anEndBeforeTheStartIsABadRequest() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(3), "11:00", "10:00", 4, BookingCategory.STUDENT),
                400, "VALIDATION_ERROR");
    }

    @Test
    void aMissingFacilityIsABadRequest() throws Exception {
        Map<String, Object> body = bookingBody(court, day(3), "10:00", "11:00", 4, BookingCategory.STUDENT);
        body.remove("facilityId");
        assertRejected(studentToken, body, 400, "VALIDATION_ERROR");
    }

    @Test
    void timesOffTheSlotGridBreakARule() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(3), "10:10", "11:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void tooLongABookingBreaksARule() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(3), "10:00", "14:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void moreParticipantsThanCapacityBreaksARule() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(3), "10:00", "11:00", 11, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void outsideOperatingHoursBreaksARule() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(3), "05:00", "06:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void pastAndTooDistantDatesBreakARule() throws Exception {
        assertRejected(studentToken, bookingBody(court, day(-1), "10:00", "11:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
        assertRejected(studentToken, bookingBody(court, day(40), "10:00", "11:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void studentsCannotBookInstitutionalEvents() throws Exception {
        assertRejected(studentToken,
                bookingBody(court, day(3), "10:00", "11:00", 4, BookingCategory.INSTITUTIONAL_EVENT),
                403, "ACCESS_DENIED");
    }

    @Test
    void anUnknownFacilityIsNotFound() throws Exception {
        Map<String, Object> body = bookingBody(court, day(3), "10:00", "11:00", 4, BookingCategory.STUDENT);
        body.put("facilityId", 999_999_999L);
        assertRejected(studentToken, body, 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void anInactiveFacilityCannotBeBooked() throws Exception {
        facilityDataService.update(court.getId(), new FacilityUpdate(null, null, null, null, null, null, false, null));

        assertRejected(studentToken, bookingBody(court, day(3), "10:00", "11:00", 4, BookingCategory.STUDENT),
                422, "BUSINESS_RULE_VIOLATION");
    }

    // ------------------------------------------------------------------ alternatives and availability

    @Test
    void alternativesAreOfferedWhenTheSlotIsTaken() throws Exception {
        Facility unique = newFacility(SportType.BADMINTON, 10, "Unique location " + UUID.randomUUID());
        LocalDate date = day(3);
        book(studentToken, unique, date, "10:00", "11:00", 10, BookingCategory.STUDENT);
        String otherToken = tokenFor(newUser(Role.STUDENT));

        postJson("/api/v1/scheduling/alternatives", otherToken,
                bookingBody(unique, date, "10:00", "11:00", 10, BookingCategory.STUDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requestedSlotAvailable").value(false))
                .andExpect(jsonPath("$.data.requestedDecision.outcome").value("REJECT"))
                .andExpect(jsonPath("$.data.alternatives[0].rank").value(1))
                .andExpect(jsonPath("$.data.alternatives[0].sameFacility").value(true))
                .andExpect(jsonPath("$.data.alternatives[0].facilityId").value(unique.getId()));
    }

    @Test
    void availabilityListsTheFreeWindowsAroundBookings() throws Exception {
        LocalDate date = day(3);
        long id = book(studentToken, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);
        String url = "/api/v1/facilities/availability?date=" + date + "&facilityId=" + court.getId();

        getJson(url, studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].bookable").value(true))
                .andExpect(jsonPath("$.data.content[0].freeWindows", hasSize(2)))
                .andExpect(jsonPath("$.data.content[0].freeWindows[0].startTime", startsWith("06:00")))
                .andExpect(jsonPath("$.data.content[0].freeWindows[0].endTime", startsWith("10:00")))
                .andExpect(jsonPath("$.data.content[0].freeWindows[1].startTime", startsWith("11:00")))
                .andExpect(jsonPath("$.data.content[0].freeWindows[1].endTime", startsWith("22:00")));

        patchWithoutBody("/api/v1/bookings/" + id + "/cancel", studentToken).andExpect(status().isOk());

        getJson(url, studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].freeWindows", hasSize(1)));
    }

    @Test
    void onlyEligibleRolesSeeOverrideWindowsAndMaintenanceStaysBlocked() throws Exception {
        LocalDate date = day(3);
        book(studentToken, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));
        String facultyToken = tokenFor(newUser(Role.FACULTY_STAFF));
        postJson("/api/v1/admin/facilities/" + court.getId() + "/maintenance", adminToken, Map.of(
                "startDateTime", date + "T12:00:00", "endDateTime", date + "T13:00:00",
                "reason", "Court maintenance")).andExpect(status().isCreated());

        String url = "/api/v1/facilities/availability?date=" + date + "&facilityId=" + court.getId();
        getJson(url, studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].overrideWindows", hasSize(0)));

        for (String token : List.of(facultyToken, adminToken)) {
            getJson(url, token).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.content[0].freeWindows[0].endTime", startsWith("10:00")))
                    .andExpect(jsonPath("$.data.content[0].overrideWindows", hasSize(2)))
                    .andExpect(jsonPath("$.data.content[0].overrideWindows[0].startTime", startsWith("06:00")))
                    .andExpect(jsonPath("$.data.content[0].overrideWindows[0].endTime", startsWith("12:00")))
                    .andExpect(jsonPath("$.data.content[0].overrideWindows[1].startTime", startsWith("13:00")));
        }
    }

    @Test
    void availabilityRejectsDatesOutsideTheBookingWindow() throws Exception {
        getJson("/api/v1/facilities/availability?date=" + day(-1), studentToken).andExpect(status().isUnprocessableEntity());
        getJson("/api/v1/facilities/availability?date=" + day(40), studentToken).andExpect(status().isUnprocessableEntity());
        getJson("/api/v1/facilities/availability", studentToken).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ audit and performance

    @Test
    void bookingsAndCancellationsAreAuditedAndCounted() throws Exception {
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));
        long id = book(studentToken, court, day(3), "10:00", "11:00", 4, BookingCategory.STUDENT);
        patchJson("/api/v1/bookings/" + id + "/cancel", studentToken, Map.of("reason", "No longer needed"))
                .andExpect(status().isOk());

        getJson("/api/v1/admin/audit-logs?action=BOOKING_CREATED&entityId=" + id, adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].actorId").value(student.getId()))
                .andExpect(jsonPath("$.data.content[0].entityType").value("BOOKING"));
        getJson("/api/v1/admin/audit-logs?action=BOOKING_CANCELLED&entityId=" + id, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].reason").value("No longer needed"));

        getJson("/api/v1/admin/performance", adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operations[?(@.operation=='booking.create')]").isNotEmpty())
                .andExpect(jsonPath("$.data.operations[?(@.operation=='booking.cancel')]").isNotEmpty())
                .andExpect(jsonPath("$.data.bookingsByStatus").isArray());
        getJson("/api/v1/admin/audit-logs?action=BOOKING_CREATED", adminToken)
                .andExpect(jsonPath("$.data.totalElements", greaterThanOrEqualTo(1)));
    }
    
    @Test
    void bookingSearchRejectsReversedDateRange() throws Exception {
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));

        getJson("/api/v1/bookings?fromDate=2026-11-10&toDate=2026-11-09", adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void ownBookingSearchRejectsReversedDateRange() throws Exception {
        getJson("/api/v1/bookings/my?fromDate=2026-11-10&toDate=2026-11-09", studentToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void bookingSearchRejectsInvalidPagination() throws Exception {
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));

        getJson("/api/v1/bookings?page=-1", adminToken)
                .andExpect(status().isBadRequest());

        getJson("/api/v1/bookings?size=0", adminToken)
                .andExpect(status().isBadRequest());
    }

    @Test
    void bookingSearchRejectsUnsupportedSorting() throws Exception {
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));

        getJson("/api/v1/bookings?sort=passwordHash", adminToken)
                .andExpect(status().isBadRequest());

        getJson("/api/v1/bookings?sort=date&direction=random", adminToken)
                .andExpect(status().isBadRequest());
    }

    @Test
    void auditSearchRejectsReversedTimeRange() throws Exception {
        String adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));

        getJson("/api/v1/admin/audit-logs"
                + "?from=2026-11-10T12:00:00Z"
                + "&to=2026-11-10T11:00:00Z", adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }
}