package com.campus.scheduling.engine.wt;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.support.AbstractIntegrationTest;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

@TestPropertySource(properties = {"app.email.from=bookings@campus.test", "management.health.mail.enabled=false"})
class OverrideIntegrationTest extends AbstractIntegrationTest {

    @MockitoBean
    private JavaMailSender mailSender;

    private static final String REASON = "Annual sports day for the whole campus";

    private Facility ground;
    private User student;
    private String studentToken;
    private String adminToken;
    private LocalDate date;

    @BeforeEach
    void setUp() {
        ground = newFacility(SportType.FOOTBALL, 20);
        student = newUser(Role.STUDENT);
        studentToken = tokenFor(student);
        adminToken = tokenFor(newUser(Role.SYSTEM_ADMIN));
        date = day(5);
    }

    private Map<String, Object> overrideBody(String start, String end, int participants, String reason) {
        Map<String, Object> body = bookingBody(ground, date, start, end, participants,
                BookingCategory.INSTITUTIONAL_EVENT);
        body.put("overrideRequested", true);
        body.put("overrideReason", reason);
        return body;
    }

    private long confirmedCount() {
        return jdbcTemplate.queryForObject(
                "select count(*) from bookings where facility_id = ? and status = 'CONFIRMED'",
                Long.class, ground.getId());
    }

    @Test
    void anAuthorizedAdminDisplacesALowerPriorityBookingAndEverythingIsAudited() throws Exception {
        long victimId = book(studentToken, ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);

        ResultActions result = postJson("/api/v1/bookings", adminToken, overrideBody("10:00", "12:00", 15, REASON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.policyReference").value("PRIORITY_OVERRIDE:INSTITUTIONAL_EVENT"))
                .andExpect(jsonPath("$.data.booking.priorityWeight").value(30));
        var body = read(result);
        long newId = body.at("/data/booking/id").asLong();
        assertThat(body.at("/data/displacedBookingIds/0").asLong()).isEqualTo(victimId);

        getJson("/api/v1/bookings/" + victimId, studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPLACED"))
                .andExpect(jsonPath("$.data.statusReason", containsString("priority override")));
        assertThat(confirmedCount()).isEqualTo(1);

        ArgumentCaptor<SimpleMailMessage> email = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(email.capture());
        assertThat(email.getValue().getTo()).containsExactly(student.getEmail());
        assertThat(email.getValue().getText()).contains(ground.getName(), date.toString(),
                "10:00 to 11:00", "Booking reference: " + victimId);

        getJson("/api/v1/admin/audit-logs?action=PRIORITY_OVERRIDE&entityId=" + newId, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].reason").value(REASON));
        getJson("/api/v1/admin/audit-logs?action=BOOKING_DISPLACED&entityId=" + victimId, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void emailFailureDoesNotUndoDisplacementOfAStudentsOthersBooking() throws Exception {
        long victimId = book(studentToken, ground, date, "10:00", "11:00", 10, BookingCategory.OTHERS);
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

        postJson("/api/v1/bookings", adminToken, overrideBody("10:00", "11:00", 10, REASON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.displacedBookingIds[0]").value(victimId));

        getJson("/api/v1/bookings/" + victimId, studentToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPLACED"));
        verify(mailSender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
    }

    @Test
    void aShortJustificationIsRefusedAndTheRefusalIsAudited() throws Exception {
        long victimId = book(studentToken, ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);

        postJson("/api/v1/bookings", adminToken, overrideBody("10:00", "11:00", 15, "too short"))
                .andExpect(status().isConflict());

        getJson("/api/v1/bookings/" + victimId, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        verifyNoInteractions(mailSender);
        getJson("/api/v1/admin/audit-logs?action=BOOKING_REJECTED&entityId=" + ground.getId(), adminToken)
                .andExpect(jsonPath("$.data.totalElements", greaterThanOrEqualTo(1)));
    }

    @Test
    void anOverrideWithoutTheFlagNeverDisplacesAnything() throws Exception {
        long victimId = book(studentToken, ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);

        postJson("/api/v1/bookings", adminToken,
                bookingBody(ground, date, "10:00", "11:00", 15, BookingCategory.INSTITUTIONAL_EVENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("WAITLISTED"));

        getJson("/api/v1/bookings/" + victimId, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void equalPriorityIsNeverDisplaced() throws Exception {
        long firstEvent = book(adminToken, ground, date, "10:00", "11:00", 15, BookingCategory.INSTITUTIONAL_EVENT);
        String secondAdmin = tokenFor(newUser(Role.INSTITUTIONAL_ADMIN));

        postJson("/api/v1/bookings", secondAdmin, overrideBody("10:00", "11:00", 15, REASON))
                .andExpect(status().isConflict());

        getJson("/api/v1/bookings/" + firstEvent, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void studentsCannotRequestAnOverride() throws Exception {
        User other = newUser(Role.STUDENT);
        long victimId = book(tokenFor(other), ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);

        Map<String, Object> body = bookingBody(ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);
        body.put("overrideRequested", true);
        body.put("overrideReason", REASON);
        postJson("/api/v1/bookings", studentToken, body)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));

        getJson("/api/v1/bookings/" + victimId, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void anOverrideMayDisplaceOnlyALimitedNumberOfBookings() throws Exception {
        for (String start : new String[] {"10:00", "10:30", "11:00", "11:30"}) {
            String end = start.equals("10:00") ? "10:30" : start.equals("10:30") ? "11:00"
                    : start.equals("11:00") ? "11:30" : "12:00";
            book(studentToken, ground, date, start, end, 10, BookingCategory.STUDENT);
        }

        postJson("/api/v1/bookings", adminToken, overrideBody("10:00", "12:00", 15, REASON))
                .andExpect(status().isConflict());

        assertThat(confirmedCount()).isEqualTo(4);
    }

    @Test
    void anOverrideCannotFixAHardRuleViolation() throws Exception {
        long victimId = book(studentToken, ground, date, "10:00", "11:00", 10, BookingCategory.STUDENT);

        postJson("/api/v1/bookings", adminToken, overrideBody("10:00", "11:00", 25, REASON))
                .andExpect(status().isUnprocessableEntity());

        getJson("/api/v1/bookings/" + victimId, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        assertThat(confirmedCount()).isEqualTo(1);
    }

    @Test
    void facultyOverrideDisplacesStudentAndCreatesAuditedConfirmedBooking() throws Exception {
        long victimId = book(studentToken, ground, date, "19:00", "20:00", 4, BookingCategory.STUDENT);
        String facultyToken = tokenFor(newUser(Role.FACULTY_STAFF));
        Map<String, Object> body = bookingBody(ground, date, "19:00", "20:00", 4, BookingCategory.FACULTY_STAFF);
        body.put("overrideRequested", true);
        body.put("overrideReason", REASON);
        ResultActions result = postJson("/api/v1/bookings", facultyToken, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.booking.policyReference").value("PRIORITY_OVERRIDE:FACULTY_STAFF"))
                .andExpect(jsonPath("$.data.displacedBookingIds[0]").value(victimId));
        long newId = read(result).at("/data/booking/id").asLong();
        getJson("/api/v1/bookings/" + victimId, studentToken)
                .andExpect(jsonPath("$.data.status").value("DISPLACED"));
        getJson("/api/v1/admin/audit-logs?action=PRIORITY_OVERRIDE&entityId=" + newId, adminToken)
                .andExpect(jsonPath("$.data.totalElements").value(1));
        assertThat(confirmedCount()).isEqualTo(1);
        getJson("/api/v1/admin/audit-logs", facultyToken).andExpect(status().isForbidden());
    }

    @Test
    void facultyCannotOverrideAnotherFacultyReservation() throws Exception {
        String firstFaculty = tokenFor(newUser(Role.FACULTY_STAFF));
        long victimId = book(firstFaculty, ground, date, "19:00", "20:00", 4, BookingCategory.FACULTY_STAFF);
        Map<String, Object> body = bookingBody(ground, date, "19:00", "20:00", 4, BookingCategory.FACULTY_STAFF);
        body.put("overrideRequested", true);
        body.put("overrideReason", REASON);
        postJson("/api/v1/bookings", tokenFor(newUser(Role.FACULTY_STAFF)), body)
                .andExpect(status().isForbidden());
        getJson("/api/v1/bookings/" + victimId, adminToken)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        assertThat(confirmedCount()).isEqualTo(1);
    }

}