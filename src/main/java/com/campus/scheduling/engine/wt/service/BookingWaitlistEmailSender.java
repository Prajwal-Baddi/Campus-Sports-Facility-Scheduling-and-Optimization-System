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

import com.campus.scheduling.engine.os.service.WaitlistedBookingConfirmed;

@Service
public class BookingWaitlistEmailSender {

    private static final Logger log = LoggerFactory.getLogger(BookingWaitlistEmailSender.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public BookingWaitlistEmailSender(ObjectProvider<JavaMailSender> mailSenderProvider,
                                          @Value("${app.email.from:}") String fromAddress,
                                          @Value("${spring.mail.username:}") String smtpUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress.isBlank() ? smtpUsername : fromAddress;
    }

    @TransactionalEventListener
    public void notifyOwner(WaitlistedBookingConfirmed confirmed) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromAddress.isBlank()) {
            log.warn("Waitlist confirmation email for booking {} skipped because SMTP or sender is missing",
                    confirmed.bookingId());
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(confirmed.recipientEmail());
        message.setSubject("Campus Sports waitlisted booking confirmed");
        message.setText("""
                Your waitlisted booking is now confirmed. A slot has become available and has been allocated to you.

                Booking reference: %s
                Facility: %s
                Date: %s
                Time: %s to %s (campus local time)

                The facility is now reserved for you at the time above. Sign in to Campus Sports and open My bookings to view your confirmed booking.
                """.formatted(confirmed.bookingId(), confirmed.facilityName(), confirmed.date(),
                confirmed.startTime(), confirmed.endTime()));

        try {
            mailSender.send(message);
        } catch (MailException ex) {
            log.warn("Waitlist confirmation email for booking {} could not be sent ({})",
                    confirmed.bookingId(), ex.getClass().getSimpleName());
        }
    }
}
