package com.campus.scheduling.engine.wt;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WaitlistApiIntegrationTest extends AbstractIntegrationTest {

    @Test
    void campusAccountsGoFirstAndKeepTheirJoinOrder() throws Exception {
        String holder = tokenFor(newUser(Role.STUDENT));
        String gmail = tokenWithDomain("gmail.com");
        String firstCampus = tokenWithDomain("kletech.ac.in");
        String secondCampus = tokenWithDomain("kletech.ac.in");
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(3);
        Map<String, Object> body = bookingBody(court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);
        long original = book(holder, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);

        for (String token : new String[] {gmail, firstCampus, secondCampus}) {
            postJson("/api/v1/waitlist", token, body).andExpect(status().isOk());
        }
        postJson("/api/v1/waitlist", firstCampus, body).andExpect(status().isOk());

        patchWithoutBody("/api/v1/bookings/" + original + "/cancel", holder).andExpect(status().isOk());
        long first = promotedBooking(firstCampus);
        getJson("/api/v1/bookings/" + first, firstCampus).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        getJson("/api/v1/waitlist/my", gmail).andExpect(jsonPath("$.data[0].promotedBookingId").doesNotExist());
        getJson("/api/v1/waitlist/my", secondCampus).andExpect(jsonPath("$.data[0].promotedBookingId").doesNotExist());

        patchWithoutBody("/api/v1/bookings/" + first + "/cancel", firstCampus).andExpect(status().isOk());
        long second = promotedBooking(secondCampus);
        patchWithoutBody("/api/v1/bookings/" + second + "/cancel", secondCampus).andExpect(status().isOk());
        promotedBooking(gmail);
    }

    @Test
    void leavingRemovesOnlyTheCallersEntryAndReschedulingPromotesTheNextUser() throws Exception {
        String holder = tokenFor(newUser(Role.STUDENT));
        String gmail = tokenWithDomain("gmail.com");
        String campus = tokenWithDomain("kletech.ac.in");
        Facility court = newFacility(SportType.BADMINTON, 10);
        LocalDate date = day(3);
        Map<String, Object> body = bookingBody(court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);
        long original = book(holder, court, date, "10:00", "11:00", 4, BookingCategory.STUDENT);

        postJson("/api/v1/waitlist", gmail, body).andExpect(status().isOk());
        long campusEntry = read(postJson("/api/v1/waitlist", campus, body).andExpect(status().isOk()))
                .at("/data/id").asLong();
        String leave = "/api/v1/waitlist/" + campusEntry + "/leave";
        patchWithoutBody(leave, gmail).andExpect(status().isNotFound());
        patchWithoutBody(leave, campus).andExpect(status().isNoContent());
        getJson("/api/v1/waitlist/my", campus).andExpect(jsonPath("$.data").isEmpty());

        patchJson("/api/v1/bookings/" + original + "/reschedule", holder,
                Map.of("newDate", date.toString(), "newStartTime", "11:00", "newEndTime", "12:00"))
                .andExpect(status().isOk());
        promotedBooking(gmail);
    }

    private long promotedBooking(String token) throws Exception {
        return read(getJson("/api/v1/waitlist/my", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].promotedBookingId").isNumber()))
                .at("/data/0/promotedBookingId").asLong();
    }

    private String tokenWithDomain(String domain) {
        return tokenFor(userDataService.create("Waitlist user", UUID.randomUUID() + "@" + domain,
                passwordEncoder.encode(PASSWORD), Role.STUDENT));
    }
}
