
package com.campus.scheduling.engine.dbms.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campus.scheduling.engine.dbms.entity.EmailVerificationToken;

import jakarta.persistence.LockModeType;

public interface EmailVerificationTokenRepository
        extends JpaRepository<EmailVerificationToken, Long> {

    boolean existsByUserIdAndEmailAndExpiresAtAfter(Long userId, String email, Instant expiresAt);

    /**
     * Initial lookup to identify the token's associated user.
     *
     * This lookup does not acquire a pessimistic lock.
     * The verification service must reload and validate the token
     * after acquiring the user lock.
     */
    @Query("""
            SELECT token
            FROM EmailVerificationToken token
            WHERE token.tokenHash = :tokenHash
            """)
    Optional<EmailVerificationToken> findByTokenHash(
            @Param("tokenHash") String tokenHash);

    /**
     * Locks the token for single-use consumption.
     *
     * The verification service must acquire the associated
     * user lock before calling this method.
     *
     * Must execute inside an active database transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT token
            FROM EmailVerificationToken token
            JOIN FETCH token.user
            WHERE token.tokenHash = :tokenHash
            """)
    Optional<EmailVerificationToken> findByTokenHashForUpdate(
            @Param("tokenHash") String tokenHash);


/**
 * Retrieves the associated user ID without loading the token entity.
 *
 * The verification workflow uses this ID to lock the user first,
 * then locks and validates the token.
 */
@Query("""
        SELECT token.user.id
        FROM EmailVerificationToken token
        WHERE token.tokenHash = :tokenHash
        """)
Optional<Long> findUserIdByTokenHash(
        @Param("tokenHash") String tokenHash);

}
