
package com.campus.scheduling.engine.wt.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.EmailVerificationToken;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.repository.EmailVerificationTokenRepository;
import com.campus.scheduling.engine.dbms.repository.UserRepository;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;
import com.campus.scheduling.engine.wt.security.VerificationTokenService;

/**
 * Email verification workflow (E1).
 *
 * Token records and user verification status are stored by E4.
 * All writes execute through E3's TransactionalExecutor.
 *
 * Raw verification tokens must never be logged or stored.
 */
@Service
public class EmailVerificationService {

    private static final Duration TOKEN_VALIDITY = Duration.ofMinutes(15);
    private static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final VerificationTokenService tokenService;
    private final TransactionalExecutor executor;
    private final Clock clock;

    public EmailVerificationService(
            UserRepository userRepository,
            EmailVerificationTokenRepository tokenRepository,
            VerificationTokenService tokenService,
            TransactionalExecutor executor,
            Clock clock) {

        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.tokenService = tokenService;
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * Internal result used by the email delivery workflow.
     *
     * Never expose this record through a REST response.
     */
    public record IssuedVerification(
            String email,
            String rawToken,
            Instant expiresAt) {
    }

    /**
     * Creates a verification token for an existing user.
     *
     * The token is returned only to trusted backend code
     * responsible for sending the verification email.
     *
     * This method does not send email.
     */
    public IssuedVerification issueToken(Long userId) {

        if (userId == null) {
            throw new InvalidRequestException(
                    "A valid user ID is required.");
        }

        return executor.execute("email.verification.issue", () -> {

            // Lock the user before creating the token.
            User user = userRepository.findByIdForUpdate(userId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException("User", userId));

            if (!user.isActive()) {
                throw new InvalidRequestException(
                        "Email verification is unavailable for inactive accounts.");
            }

            if (user.isEmailVerified()) {
                throw new InvalidRequestException(
                        "This email address is already verified.");
            }

            if (!user.hasInstitutionalEmail()) {
                throw new InvalidRequestException("A KLE Tech email address is required for booking priority.");
            }

            Instant expiresAt = Instant.now(clock).plus(TOKEN_VALIDITY);
            if (tokenRepository.existsByUserIdAndEmailAndExpiresAtAfter(
                    userId, user.getEmail(), expiresAt.minus(RESEND_INTERVAL))) {
                throw new InvalidRequestException("Please wait one minute before requesting another verification email.");
            }

            String rawToken = tokenService.generateToken();
            String tokenHash = tokenService.hashToken(rawToken);

            EmailVerificationToken verificationToken =
                    new EmailVerificationToken(
                            user,
                            tokenHash,
                            expiresAt
                    );

            tokenRepository.saveAndFlush(verificationToken);

            return new IssuedVerification(
                    user.getEmail(),
                    rawToken,
                    expiresAt
            );
        });
    }

    /**
     * Verifies an email using a single-use token.
     *
     * Lock order:
     * 1. Find the associated user ID using a scalar query.
     * 2. Lock the user.
     * 3. Lock and reload the token.
     * 4. Validate token and email.
     * 5. Update user and consume token atomically.
     */
    public void verifyEmail(String rawToken) {

        // Validate format before entering the transaction.
        String tokenHash = tokenService.hashToken(rawToken);

        executor.execute("email.verification.confirm", () -> {

            Long userId = tokenRepository
                    .findUserIdByTokenHash(tokenHash)
                    .orElseThrow(() ->
                            new InvalidRequestException(
                                    "Invalid or expired verification token."));

            // Acquire the user lock first.
            User user = userRepository.findByIdForUpdate(userId)
                    .orElseThrow(() ->
                            new InvalidRequestException(
                                    "Invalid or expired verification token."));

            // Lock and reload the token after locking the user.
            EmailVerificationToken token = tokenRepository
                    .findByTokenHashForUpdate(tokenHash)
                    .orElseThrow(() ->
                            new InvalidRequestException(
                                    "Invalid or expired verification token."));

            Instant now = Instant.now(clock);

            if (!user.isActive()) {
                throw new InvalidRequestException(
                        "This account is inactive.");
            }

            if (!token.isUsable(now)) {
                throw new InvalidRequestException(
                        "Verification token has expired or was already used.");
            }

            if (!Objects.equals(
                    user.getEmail(),
                    token.getEmail())) {

                throw new InvalidRequestException(
                        "The registered email address has changed. "
                                + "Request a new verification email.");
            }

            if (user.isEmailVerified()) {
                throw new InvalidRequestException(
                        "This email address is already verified.");
            }

            // Both changes belong to the same transaction.
            user.setEmailVerified(true);
            token.consume(now);

            userRepository.save(user);
            tokenRepository.save(token);

            return null;
        });
    }
}
