package com.campus.scheduling.engine.wt;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.support.AbstractIntegrationTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@TestPropertySource(properties = {"app.email.from=bookings@campus.test", "management.health.mail.enabled=false"})
class WaitlistNotificationIntegrationTest extends AbstractIntegrationTest {

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void onlyThePromotedOwnerReceivesOneConfirmationEmail() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        var recipient = newUser(Role.FACULTY_STAFF);
        String waiter = tokenFor(recipient);
        long queued = book(waiter, court, date, "06:00", "07:00", 2, BookingCategory.FACULTY_STAFF);
        String lowerPriority = tokenFor(newUser(Role.STUDENT));
        long other = book(lowerPriority, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        verifyNoInteractions(mailSender);

        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of())
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + queued, waiter)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        getJson("/api/v1/bookings/" + other, lowerPriority)
                .andExpect(jsonPath("$.data.status").value("WAITLISTED"));
        var email = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(email.capture());
        assertThat(email.getValue().getTo()).containsExactly(recipient.getEmail());
        assertThat(email.getValue().getFrom()).isEqualTo("bookings@campus.test");
        assertThat(email.getValue().getSubject()).isEqualTo("Campus Sports waitlisted booking confirmed");
        assertThat(email.getValue().getText()).contains("Your waitlisted booking is now confirmed",
                "Booking reference: " + queued, court.getName(), date.toString(), "06:00 to 07:00");
        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of())
                .andExpect(status().isConflict());
        verifyNoMoreInteractions(mailSender);
    }

    @Test
    void reschedulingAlsoNotifiesThePromotedOwner() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        var recipient = newUser(Role.STUDENT);
        String waiter = tokenFor(recipient);
        long queued = book(waiter, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        verifyNoInteractions(mailSender);
        patchJson("/api/v1/bookings/" + original + "/reschedule", owner,
                Map.of("newDate", date.toString(), "newStartTime", "09:00", "newEndTime", "10:00"))
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + queued, waiter)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        var email = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(email.capture());
        assertThat(email.getValue().getTo()).containsExactly(recipient.getEmail());
        assertThat(email.getValue().getText()).contains("Booking reference: " + queued);
    }

    @Test
    void emailFailureDoesNotUndoTheCommittedBooking() throws Exception {
        var court = newFacility(SportType.BADMINTON, 10);
        var date = day(3);
        String owner = tokenFor(newUser(Role.STUDENT));
        long original = book(owner, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        String waiter = tokenFor(newUser(Role.STUDENT));
        long queued = book(waiter, court, date, "06:00", "07:00", 2, BookingCategory.STUDENT);
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(SimpleMailMessage.class));
        patchJson("/api/v1/bookings/" + original + "/cancel", owner, Map.of())
                .andExpect(status().isOk());
        getJson("/api/v1/bookings/" + original, owner)
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        getJson("/api/v1/bookings/" + queued, waiter)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        verify(mailSender).send(any(SimpleMailMessage.class));
    }
}
