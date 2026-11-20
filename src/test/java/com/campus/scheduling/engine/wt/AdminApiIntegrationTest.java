package com.campus.scheduling.engine.wt;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.support.AbstractIntegrationTest;

class AdminApiIntegrationTest extends AbstractIntegrationTest {

    private String adminToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));
        studentToken = tokenFor(newUser(Role.STUDENT));
    }

    private static Map<String, Object> facilityBody(String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("sportType", "TABLE_TENNIS");
        body.put("location", "Admin Hall");
        body.put("capacity", 8);
        body.put("openingTime", "06:00");
        body.put("closingTime", "22:00");
        return body;
    }

    private long createFacilityViaApi(String name) throws Exception {
        return read(postJson("/api/v1/admin/facilities", adminToken, facilityBody(name))
                .andExpect(status().isCreated())).at("/data/id").asLong();
    }

    // ------------------------------------------------------------------ facilities

    @Test
    void creatingAFacilityIsAuditedAndDuplicatesAreRefused() throws Exception {
        String name = "ITAdmin-" + UUID.randomUUID();

        long id = read(postJson("/api/v1/admin/facilities", adminToken, facilityBody(name))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/facilities/")))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.capacity").value(8))).at("/data/id").asLong();

        getJson("/api/v1/admin/audit-logs?action=FACILITY_CREATED&entityId=" + id, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1));
        postJson("/api/v1/admin/facilities", adminToken, facilityBody(name.toUpperCase()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void invalidFacilitiesAreRejected() throws Exception {
        Map<String, Object> backwards = facilityBody("ITAdmin-" + UUID.randomUUID());
        backwards.put("openingTime", "22:00");
        backwards.put("closingTime", "06:00");
        postJson("/api/v1/admin/facilities", adminToken, backwards)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        Map<String, Object> noCapacity = facilityBody("ITAdmin-" + UUID.randomUUID());
        noCapacity.put("capacity", 0);
        postJson("/api/v1/admin/facilities", adminToken, noCapacity).andExpect(status().isBadRequest());

        Map<String, Object> unknownSport = facilityBody("ITAdmin-" + UUID.randomUUID());
        unknownSport.put("sportType", "CHESS");
        postJson("/api/v1/admin/facilities", adminToken, unknownSport)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void updatingAFacilityIsAuditedOnlyWhenSomethingChanges() throws Exception {
        long id = createFacilityViaApi("ITAdmin-" + UUID.randomUUID());
        Map<String, Object> change = Map.of("capacity", 12, "restrictions", "Indoor shoes only");

        patchJson("/api/v1/admin/facilities/" + id, adminToken, change)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.capacity").value(12))
                .andExpect(jsonPath("$.data.restrictions").value("Indoor shoes only"));
        patchJson("/api/v1/admin/facilities/" + id, adminToken, change).andExpect(status().isOk());

        getJson("/api/v1/admin/audit-logs?action=FACILITY_UPDATED&entityId=" + id, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].metadata", containsString("capacity")));
    }

    @Test
    void invalidUpdatesAreRejected() throws Exception {
        long id = createFacilityViaApi("ITAdmin-" + UUID.randomUUID());

        patchJson("/api/v1/admin/facilities/" + id, adminToken, Map.of()).andExpect(status().isBadRequest());
        patchJson("/api/v1/admin/facilities/999999999", adminToken, Map.of("capacity", 5))
                .andExpect(status().isNotFound());
        // only the opening time is sent, but the combined result (23:00 to 22:00) is invalid
        patchJson("/api/v1/admin/facilities/" + id, adminToken, Map.of("openingTime", "23:00"))
                .andExpect(status().isBadRequest());
        // "Cricket Ground" is a seeded facility name
        patchJson("/api/v1/admin/facilities/" + id, adminToken, Map.of("name", "cricket ground"))
                .andExpect(status().isConflict());
        patchJson("/api/v1/admin/facilities/" + id, studentToken, Map.of("capacity", 5))
                .andExpect(status().isForbidden());
    }

    @Test
    void inactiveFacilitiesAreHiddenFromNonAdmins() throws Exception {
        String name = "ITAdmin-" + UUID.randomUUID();
        long id = createFacilityViaApi(name);
        patchJson("/api/v1/admin/facilities/" + id, adminToken, Map.of("active", false)).andExpect(status().isOk());

        getJson("/api/v1/facilities/" + id, studentToken).andExpect(status().isNotFound());
        getJson("/api/v1/facilities/" + id, adminToken).andExpect(status().isOk());
        getJson("/api/v1/facilities?name=" + name, studentToken)
                .andExpect(jsonPath("$.data.content", hasSize(0)));
        getJson("/api/v1/facilities?active=false&name=" + name, adminToken)
                .andExpect(jsonPath("$.data.content", hasSize(1)));
    }

    // ------------------------------------------------------------------ maintenance

    @Test
    void maintenanceReportsOverlappingBookingsAndBlocksNewOnes() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(4);
        long inside = book(studentToken, court, date, "09:00", "10:00", 4, BookingCategory.STUDENT);
        long outside = book(studentToken, court, date, "14:00", "15:00", 4, BookingCategory.STUDENT);

        var created = read(postJson("/api/v1/admin/facilities/" + court.getId() + "/maintenance", adminToken,
                Map.of("startDateTime", date.atTime(8, 0).toString(),
                        "endDateTime", date.atTime(12, 0).toString(),
                        "reason", "Court resurfacing"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.overlapListComplete").value(true)));
        assertThat(created.at("/data/overlappingConfirmedBookingIds")).hasSize(1);
        assertThat(created.at("/data/overlappingConfirmedBookingIds/0").asLong()).isEqualTo(inside);
        assertThat(inside).isNotEqualTo(outside);

        long maintenanceId = created.at("/data/id").asLong();
        getJson("/api/v1/admin/audit-logs?action=MAINTENANCE_SCHEDULED&entityId=" + maintenanceId, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // inside the window: refused. Adjacent to its end: allowed.
        postJson("/api/v1/bookings", studentToken,
                bookingBody(court, date, "10:00", "11:00", 4, BookingCategory.STUDENT))
                .andExpect(status().isUnprocessableEntity());
        book(studentToken, court, date, "12:00", "13:00", 4, BookingCategory.STUDENT);
    }

    @Test
    void invalidMaintenanceRequestsAreRejected() throws Exception {
        Facility court = newFacility(SportType.BADMINTON, 10);
        String url = "/api/v1/admin/facilities/" + court.getId() + "/maintenance";

        postJson(url, adminToken, Map.of("startDateTime", day(-2).atTime(8, 0).toString(),
                "endDateTime", day(-1).atTime(8, 0).toString(), "reason", "Already over"))
                .andExpect(status().isUnprocessableEntity());
        postJson(url, adminToken, Map.of("startDateTime", day(1).atTime(0, 0).toString(),
                "endDateTime", day(401).atTime(0, 0).toString(), "reason", "Far too long"))
                .andExpect(status().isUnprocessableEntity());
        postJson(url, adminToken, Map.of("startDateTime", day(1).atTime(8, 0).toString(),
                "endDateTime", day(1).atTime(12, 0).toString(), "reason", " "))
                .andExpect(status().isBadRequest());
        postJson("/api/v1/admin/facilities/999999999/maintenance", adminToken,
                Map.of("startDateTime", day(1).atTime(8, 0).toString(),
                        "endDateTime", day(1).atTime(12, 0).toString(), "reason", "Nothing there"))
                .andExpect(status().isNotFound());
        postJson(url, studentToken, Map.of("startDateTime", day(1).atTime(8, 0).toString(),
                "endDateTime", day(1).atTime(12, 0).toString(), "reason", "Not allowed"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ sorting and ranges

    @Test
    void sortFieldsAreWhitelisted() throws Exception {
        getJson("/api/v1/bookings?sort=passwordHash", adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        getJson("/api/v1/facilities?sort=version", studentToken).andExpect(status().isBadRequest());
        getJson("/api/v1/admin/audit-logs?sort=metadata", adminToken).andExpect(status().isBadRequest());
        getJson("/api/v1/facilities?sort=capacity&direction=desc", studentToken).andExpect(status().isOk());
        getJson("/api/v1/facilities?direction=sideways&sort=name", studentToken).andExpect(status().isBadRequest());
    }

    @Test
void capacityCannotBeReducedBelowExistingFutureBookingParticipants() throws Exception {
    Facility court = newFacility(SportType.BADMINTON, 20);
    LocalDate date = day(4);

    book(studentToken, court, date, "09:00", "10:00", 15, BookingCategory.STUDENT);

    patchJson("/api/v1/admin/facilities/" + court.getId(), adminToken,
            Map.of("capacity", 10))
            .andExpect(status().isUnprocessableEntity());

    getJson("/api/v1/facilities/" + court.getId(), adminToken)
            .andExpect(jsonPath("$.data.capacity").value(20));
}

@Test
void operatingHoursCannotExcludeFutureConfirmedBookings() throws Exception {
    Facility court = newFacility(SportType.BADMINTON, 20);
    LocalDate date = day(4);

    book(studentToken, court, date, "20:00", "21:00", 5, BookingCategory.STUDENT);

    patchJson("/api/v1/admin/facilities/" + court.getId(), adminToken,
            Map.of("closingTime", "19:00"))
            .andExpect(status().isUnprocessableEntity());
}

@Test
void facilityCannotBeDeactivatedWithFutureConfirmedBookings() throws Exception {
    Facility court = newFacility(SportType.BADMINTON, 20);
    LocalDate date = day(4);

    book(studentToken, court, date, "09:00", "10:00", 5, BookingCategory.STUDENT);

    patchJson("/api/v1/admin/facilities/" + court.getId(), adminToken,
            Map.of("active", false))
            .andExpect(status().isUnprocessableEntity());

    getJson("/api/v1/facilities/" + court.getId(), adminToken)
            .andExpect(jsonPath("$.data.active").value(true));
}

@Test
void facilityCanBeDeactivatedWithoutFutureConfirmedBookings() throws Exception {
    Facility court = newFacility(SportType.BADMINTON, 20);

    patchJson("/api/v1/admin/facilities/" + court.getId(), adminToken,
            Map.of("active", false))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.active").value(false));
}

    @Test
    void invertedRangesAreRejected() throws Exception {
        getJson("/api/v1/admin/audit-logs?from=2026-01-02T00:00:00Z&to=2026-01-01T00:00:00Z", adminToken)
                .andExpect(status().isBadRequest());
        getJson("/api/v1/admin/performance?fromDate=2026-05-02&toDate=2026-05-01", adminToken)
                .andExpect(status().isBadRequest());
        getJson("/api/v1/bookings/my?fromDate=2026-05-02&toDate=2026-05-01", studentToken)
                .andExpect(status().isBadRequest());
    }

    
    @Test
    void auditSearchAcceptsSupportedSorting() throws Exception {
        getJson("/api/v1/admin/audit-logs?sort=action&direction=asc", adminToken)
                .andExpect(status().isOk());
    }

    @Test
    void auditSearchRejectsInvalidPagination() throws Exception {
        getJson("/api/v1/admin/audit-logs?page=-1", adminToken)
                .andExpect(status().isBadRequest());

        getJson("/api/v1/admin/audit-logs?size=0", adminToken)
                .andExpect(status().isBadRequest());
    }
}