package com.campus.scheduling.engine.wt.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import static com.campus.scheduling.support.TestData.NOW;
import static com.campus.scheduling.support.TestData.clock;
import static com.campus.scheduling.support.TestData.clockAt;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtServiceTest {

    private static final String SECRET = "test-secret-0123456789abcdef0123456789abcdef";
    private static final String OTHER_SECRET = "another-secret-0123456789abcdef0123456789";

    private final JwtService service = new JwtService(new JwtProperties(SECRET, 60, "campus-scheduling"), clock());

    @Test
    void aFreshTokenCarriesTheUserId() {
        JwtService.IssuedToken issued = service.issue(42L);

        assertThat(service.parseUserId(issued.token())).contains(42L);
        assertThat(issued.expiresAt()).isEqualTo(NOW.toInstant(ZoneOffset.UTC).plus(Duration.ofMinutes(60)));
    }

    @Test
    void everyTokenIsUnique() {
        assertThat(service.issue(1L).token()).isNotEqualTo(service.issue(1L).token());
    }

    @Test
    void anExpiredTokenIsRejected() {
        String token = service.issue(42L).token();
        JwtService later = new JwtService(new JwtProperties(SECRET, 60, "campus-scheduling"),
                clockAt(NOW.plusMinutes(61)));

        assertThat(later.parseUserId(token)).isEmpty();
    }

    @Test
    void aTokenIsStillValidJustBeforeItExpires() {
        String token = service.issue(42L).token();
        JwtService later = new JwtService(new JwtProperties(SECRET, 60, "campus-scheduling"),
                clockAt(NOW.plusMinutes(59)));

        assertThat(later.parseUserId(token)).contains(42L);
    }

    @Test
    void aTamperedSignatureIsRejected() {
        String[] parts = service.issue(42L).token().split("\\.");
        char first = parts[2].charAt(0);
        String tamperedSignature = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);

        assertThat(service.parseUserId(parts[0] + "." + parts[1] + "." + tamperedSignature)).isEmpty();
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() {
        JwtService other = new JwtService(new JwtProperties(OTHER_SECRET, 60, "campus-scheduling"), clock());

        assertThat(service.parseUserId(other.issue(42L).token())).isEmpty();
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() {
        JwtService other = new JwtService(new JwtProperties(SECRET, 60, "someone-else"), clock());

        assertThat(service.parseUserId(other.issue(42L).token())).isEmpty();
    }

    @Test
    void anUnsignedTokenIsRejected() {
        String unsigned = Jwts.builder().subject("42").issuer("campus-scheduling").compact();

        assertThat(service.parseUserId(unsigned)).isEmpty();
    }

    @Test
    void aTokenWithANonNumericSubjectIsRejected() {
        String token = Jwts.builder()
                .subject("not-a-number")
                .issuer("campus-scheduling")
                .expiration(Date.from(NOW.toInstant(ZoneOffset.UTC).plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThat(service.parseUserId(token)).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        assertThat(service.parseUserId("not-a-jwt")).isEmpty();
        assertThat(service.parseUserId("")).isEmpty();
        assertThat(service.parseUserId("a.b.c")).isEmpty();
    }

    @Test
    void propertiesAreValidatedAtStartup() {
        assertThatThrownBy(() -> new JwtProperties("short", 60, "campus-scheduling"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(null, 60, "campus-scheduling"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SECRET, 0, "campus-scheduling"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SECRET, 60, " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void thePropertiesStringNeverShowsTheSecret() {
        assertThat(new JwtProperties(SECRET, 60, "campus-scheduling").toString()).doesNotContain(SECRET);
    }
}