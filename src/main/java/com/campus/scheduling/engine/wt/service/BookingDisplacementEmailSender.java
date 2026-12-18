package com.campus.scheduling.engine.wt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import com.campus.scheduling.engine.os.service.StudentBookingDisplaced;

@Service
public class BookingDisplacementEmailSender {

    private static final Logger log = LoggerFactory.getLogger(BookingDisplacementEmailSender.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public BookingDisplacementEmailSender(ObjectProvider<JavaMailSender> mailSenderProvider,
                                          @Value("${app.email.from:}") String fromAddress,
                                          @Value("${spring.mail.username:}") String smtpUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress.isBlank() ? smtpUsername : fromAddress;
    }

    @TransactionalEventListener
    public void notifyStudent(StudentBookingDisplaced displaced) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromAddress.isBlank()) {
            log.warn("Displacement email for booking {} skipped because SMTP or sender is missing",
                    displaced.bookingId());
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(displaced.recipientEmail());
        message.setSubject("Campus Sports booking displaced");
        message.setText("""
                Your confirmed booking was displaced by a higher-priority request.

                Booking reference: %s
                Facility: %s
                Date: %s
                Time: %s to %s (campus local time)

                This booking no longer reserves the facility. Sign in to Campus Sports to find another available slot.
                """.formatted(displaced.bookingId(), displaced.facilityName(), displaced.date(),
                displaced.startTime(), displaced.endTime()));

        try {
            mailSender.send(message);
        } catch (MailException ex) {
            log.warn("Displacement email for booking {} could not be sent ({})",
                    displaced.bookingId(), ex.getClass().getSimpleName());
        }
    }
}
