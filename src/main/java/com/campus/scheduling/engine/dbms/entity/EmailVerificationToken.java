
package com.campus.scheduling.engine.dbms.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Email verification token entity (E4).
 *
 * Stores a SHA-256 hash of a verification token rather than
 * the raw token sent to the user.
 *
 * Each token is associated with the user's email address
 * at the time of issuance.
 *
 * Tokens expire and can only be consumed once.
 */
@Entity
@Table(name = "email_verification_tokens")
public class EmailVerificationToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * User who requested email verification.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * SHA-256 hash of the verification token.
     * The raw token must never be stored in PostgreSQL.
     */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /**
     * Email address for which this token was issued.
     *
     * This prevents an old token from verifying a new email
     * address after the user changes their registered email.
     */
    @Column(name = "email", nullable = false, length = 255)
    private String email;

    /**
     * Timestamp after which this token is invalid.
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /**
     * Timestamp when the token was successfully consumed.
     * Null means it has not been consumed.
     */
    @Column(name = "consumed_at")
    private Instant consumedAt;

    /**
     * Creation timestamp populated by PostgreSQL.
     */
    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    protected EmailVerificationToken() {
        // Required by JPA.
    }

    /**
     * Creates a new verification token for the user's current email.
     *
     * The token hash and expiration time are supplied by
     * the verification service.
     */
    public EmailVerificationToken(
            User user,
            String tokenHash,
            Instant expiresAt) {

        if (user == null) {
            throw new IllegalArgumentException("User must not be null.");
        }

        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new IllegalArgumentException(
                    "User must have a valid email address.");
        }

        if (tokenHash == null || !tokenHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException(
                    "Token hash must be a 64-character lowercase hexadecimal SHA-256 hash.");
        }

        if (expiresAt == null) {
            throw new IllegalArgumentException(
                    "Token expiration time must not be null.");
        }

        this.user = user;
        this.email = User.normalizeEmail(user.getEmail());
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getEmail() {
        return email;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns true when the token has reached its expiration time.
     */
    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /**
     * Returns true if the token has already been used.
     */
    public boolean isConsumed() {
        return consumedAt != null;
    }

    /**
     * A token is usable only if it has not expired or been consumed.
     */
    public boolean isUsable(Instant now) {
        return !isConsumed() && !isExpired(now);
    }

    /**
     * Marks the token as consumed.
     *
     * Must be called within a database transaction while
     * the token row is locked.
     */
    public void consume(Instant now) {
        if (!isUsable(now)) {
            throw new IllegalStateException(
                    "Verification token is expired or already consumed.");
        }

        this.consumedAt = now;
    }
}
