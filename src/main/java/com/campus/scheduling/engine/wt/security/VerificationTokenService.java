
package com.campus.scheduling.engine.wt.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

@Service
public class VerificationTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Generates a cryptographically secure, 256-bit random token.
     *
     * The returned hexadecimal token is intended to be sent
     * to the user's email address.
     *
     * Never store or log the raw token.
     */
    public String generateToken() {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(randomBytes);

        return HexFormat.of().formatHex(randomBytes);
    }

    /**
     * Returns the SHA-256 hash of the raw verification token.
     *
     * Only this hash should be stored in PostgreSQL.
     */
    public String hashToken(String rawToken) {
        if (rawToken == null || !rawToken.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Invalid verification token format.");
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawToken.toLowerCase(java.util.Locale.ROOT)
                            .getBytes(StandardCharsets.US_ASCII));

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(
                    "SHA-256 is not available.", ex);
        }
    }
}
