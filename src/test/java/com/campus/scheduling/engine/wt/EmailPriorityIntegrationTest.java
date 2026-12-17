package com.campus.scheduling.engine.wt;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.wt.service.EmailVerificationService.IssuedVerification;
import com.campus.scheduling.support.AbstractIntegrationTest;

class EmailPriorityIntegrationTest extends AbstractIntegrationTest {

    @Test
    void verifiedKleTechAccountReceivesPriorityInBookingsAndBatchPlans() throws Exception {
        User campusUser = newUserWithDomain("KLETECH.AC.IN");
        User otherUser = newUser(Role.STUDENT);
        String campusToken = tokenFor(campusUser);
        var facility = newFacility(SportType.BADMINTON, 10);
        var date = day(4);

        getJson("/api/v1/email-verification", campusToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(false));

        postJson("/api/v1/bookings", campusToken,
                bookingBody(facility, date, "10:00", "11:00", 2, BookingCategory.OTHERS))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.priorityWeight").value(5));

        postJson("/api/v1/email-verification/request", null, Map.of())
                .andExpect(status().isUnauthorized());
        postJson("/api/v1/email-verification/request", campusToken, Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(true));
        postJson("/api/v1/email-verification/request", campusToken, Map.of())
                .andExpect(status().isBadRequest());

        var sentEmail = ArgumentCaptor.forClass(IssuedVerification.class);
        verify(verificationEmailSender).sendVerificationEmail(sentEmail.capture());
        var confirmation = Map.of("token", sentEmail.getValue().rawToken());
        postJson("/api/v1/auth/verify-email", null, confirmation).andExpect(status().isOk());
        postJson("/api/v1/auth/verify-email", null, confirmation).andExpect(status().isBadRequest());

        getJson("/api/v1/email-verification", campusToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(true));

        postJson("/api/v1/bookings", campusToken,
                bookingBody(facility, date, "11:00", "12:00", 2, BookingCategory.OTHERS))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.category").value("OTHERS"))
                .andExpect(jsonPath("$.data.booking.priorityWeight").value(6))
                .andExpect(jsonPath("$.data.booking.policyReference").value("CATEGORY_WEIGHTS:OTHERS:KLETECH_EMAIL"));

        postJson("/api/v1/bookings", campusToken,
                bookingBody(facility, date, "12:00", "13:00", 2, BookingCategory.STUDENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.priorityWeight").value(10));

        var otherRequest = bookingBody(facility, date, "14:00", "15:00", 2, BookingCategory.OTHERS);
        otherRequest.put("requesterId", otherUser.getId());
        var campusRequest = bookingBody(facility, date, "14:00", "15:00", 2, BookingCategory.OTHERS);
        campusRequest.put("requesterId", campusUser.getId());
        String adminToken = tokenFor(newUser(Role.INSTITUTIONAL_ADMIN));
        postJson("/api/v1/scheduling/optimize", adminToken, Map.of("requests", List.of(otherRequest, campusRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcomes[0].allocated").value(false))
                .andExpect(jsonPath("$.data.outcomes[0].priorityWeight").value(5))
                .andExpect(jsonPath("$.data.outcomes[1].allocated").value(true))
                .andExpect(jsonPath("$.data.outcomes[1].priorityWeight").value(6));
    }

    @Test
    void rejectsSimilarDomainsAndMalformedVerificationTokens() throws Exception {
        for (String domain : List.of("kletech.ac.in.example.com", "sub.kletech.ac.in", "notkletech.ac.in")) {
            String token = tokenFor(newUserWithDomain(domain));
            postJson("/api/v1/email-verification/request", token, Map.of())
                    .andExpect(status().isBadRequest());
        }
        postJson("/api/v1/auth/verify-email", null, Map.of("token", "invalid"))
                .andExpect(status().isBadRequest());
    }

    private User newUserWithDomain(String domain) {
        return userDataService.create("Priority test user", "priority-" + UUID.randomUUID() + "@" + domain,
                passwordEncoder.encode(PASSWORD), Role.STUDENT);
    }
}
