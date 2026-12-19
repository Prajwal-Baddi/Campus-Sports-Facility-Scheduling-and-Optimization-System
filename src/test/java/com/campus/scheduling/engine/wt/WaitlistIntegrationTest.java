
package com.campus.scheduling.engine.wt;

import java.util.Map;
import org.junit.jupiter.api.Test;
import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.support.AbstractIntegrationTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class WaitlistIntegrationTest extends AbstractIntegrationTest {

    @Test
    void highestPriorityPromotesAndRepeatedSubmissionUsesSameRequest() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        String low = tokenFor(newUser(Role.STUDENT));
        String high = tokenFor(newUser(Role.FACULTY_STAFF));
        var lowBody = bookingBody(court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        long lowId = read(postJson("/api/v1/bookings", low, lowBody)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("WAITLISTED")))
                .at("/data/booking/id").asLong();
        long duplicate = read(postJson("/api/v1/bookings", low, lowBody)
                .andExpect(status().isCreated())).at("/data/booking/id").asLong();
        assertThat(duplicate).isEqualTo(lowId);
        long highId = read(postJson("/api/v1/bookings", high,
                bookingBody(court, date, "06:00", "07:00", 2, BookingCategory.FACULTY_STAFF))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("WAITLISTED")))
                .at("/data/booking/id").asLong();

        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of("reason", "Released"))
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + highId, high).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        getJson("/api/v1/bookings/" + lowId, low).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITLISTED"));

        patchJson("/api/v1/bookings/" + highId + "/cancel", high, Map.of("reason", "Released"))
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + lowId, low).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void equalPriorityRequestsPromoteInArrivalOrder() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        String first = tokenFor(newUser(Role.STUDENT));
        String second = tokenFor(newUser(Role.STUDENT));
        var body = bookingBody(court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        long firstId = read(postJson("/api/v1/bookings", first, body)).at("/data/booking/id").asLong();
        long secondId = read(postJson("/api/v1/bookings", second, body)).at("/data/booking/id").asLong();
        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of()).andExpect(status().isOk());
        getJson("/api/v1/bookings/" + firstId, first).andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        getJson("/api/v1/bookings/" + secondId, second).andExpect(jsonPath("$.data.status").value("WAITLISTED"));
    }

    @Test
    void invalidRequestsAreNotWaitlistedAndQueuedRequestsCanBeCancelled() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        String other = tokenFor(newUser(Role.STUDENT));
        postJson("/api/v1/bookings", other,
                bookingBody(court, date, "06:00", "07:00", 11, BookingCategory.STUDENT))
                .andExpect(status().isUnprocessableEntity());
        long queued = read(postJson("/api/v1/bookings", other,
                bookingBody(court, date, "06:00", "07:00", 2, BookingCategory.STUDENT))
                .andExpect(status().isCreated())).at("/data/booking/id").asLong();
        patchJson("/api/v1/bookings/" + queued + "/cancel", other, Map.of("reason", "Withdrawn"))
                .andExpect(status().isOk());
        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of("reason", "Released"))
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + queued, other).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
    @Test
    void reschedulingPromotesOnlyRequestsWhoseWholeIntervalIsFree() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        String waiter = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        long adjacent = book(owner, court, date, "07:00", "08:00", 2, BookingCategory.STUDENT);
        long queued = read(postJson("/api/v1/bookings", waiter,
                bookingBody(court, date, "06:30", "07:30", 2, BookingCategory.STUDENT))
                .andExpect(status().isCreated())).at("/data/booking/id").asLong();
        patchJson("/api/v1/bookings/" + original + "/reschedule", owner,
                Map.of("newDate", date.toString(), "newStartTime", "09:00", "newEndTime", "10:00"))
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + queued, waiter)
                .andExpect(jsonPath("$.data.status").value("WAITLISTED"));
        patchJson("/api/v1/bookings/" + adjacent + "/cancel", owner, Map.of())
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + queued, waiter)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

}
