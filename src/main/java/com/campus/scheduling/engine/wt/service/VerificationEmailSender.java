
package com.campus.scheduling.engine.wt.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends email-verification links using the configured SMTP provider.
 *
 * SMTP credentials must be supplied through environment variables
 * and must never be committed to source control.
 */
@Service
public class VerificationEmailSender {

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String verificationBaseUrl;

    public VerificationEmailSender(
            JavaMailSender mailSender,
            @Value("${app.email.from}") String fromAddress,
            @Value("${app.email.verification-url}") String verificationBaseUrl) {

        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.verificationBaseUrl = verificationBaseUrl;
    }

    public void sendVerificationEmail(
            EmailVerificationService.IssuedVerification verification) {

        String encodedToken = URLEncoder.encode(
                verification.rawToken(),
                StandardCharsets.UTF_8);

        String verificationLink =
                verificationBaseUrl + "#token=" + encodedToken;

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(fromAddress);
        message.setTo(verification.email());
        message.setSubject("Verify your Campus Sports account");

        message.setText("""
                Welcome to the Campus Sports Facility Scheduling System!

                Please verify your registered email address using this link:

                %s

                This verification link expires in 15 minutes.

                If you did not request this verification, you can ignore this email.

                Campus Sports Facility Scheduling System
                """.formatted(verificationLink));

        mailSender.send(message);
    }
}
