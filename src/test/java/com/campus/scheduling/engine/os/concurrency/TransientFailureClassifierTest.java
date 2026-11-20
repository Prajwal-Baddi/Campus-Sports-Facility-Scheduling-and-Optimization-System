package com.campus.scheduling.engine.os.concurrency;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.ConcurrentUpdateException;
import com.campus.scheduling.common.exception.ResourceBusyException;
import com.campus.scheduling.engine.os.concurrency.TransientFailureClassifier.Kind;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;

class TransientFailureClassifierTest {

    @Test
    void lockTimeoutsAndDeadlocksAreLockContention() {
        assertThat(TransientFailureClassifier.classify(new CannotAcquireLockException("timeout")))
                .isEqualTo(Kind.LOCK_CONTENTION);
        assertThat(TransientFailureClassifier.classify(new DeadlockLoserDataAccessException("deadlock", null)))
                .isEqualTo(Kind.LOCK_CONTENTION);
        assertThat(TransientFailureClassifier.classify(new PessimisticLockException("locked")))
                .isEqualTo(Kind.LOCK_CONTENTION);
        assertThat(TransientFailureClassifier.classify(new LockTimeoutException("timeout")))
                .isEqualTo(Kind.LOCK_CONTENTION);
    }

    @Test
    void versionConflictsAreRetryableAsVersionConflicts() {
        assertThat(TransientFailureClassifier.classify(
                new ObjectOptimisticLockingFailureException(Object.class, 7L))).isEqualTo(Kind.VERSION_CONFLICT);
        assertThat(TransientFailureClassifier.classify(new OptimisticLockException("stale")))
                .isEqualTo(Kind.VERSION_CONFLICT);
    }

    @Test
    void knownLockSqlStatesAreLockContentionEvenWhenWrapped() {
        for (String sqlState : new String[] {"40001", "40P01", "55P03", "HYT00"}) {
            RuntimeException wrapped = new RuntimeException("outer",
                    new IllegalStateException("middle", new SQLException("db error", sqlState)));
            assertThat(TransientFailureClassifier.classify(wrapped))
                    .as("SQLSTATE %s", sqlState).isEqualTo(Kind.LOCK_CONTENTION);
        }
    }

    @Test
    void otherSqlStatesAreNotTransient() {
        RuntimeException wrapped = new RuntimeException("outer", new SQLException("unique violation", "23505"));

        assertThat(TransientFailureClassifier.classify(wrapped)).isEqualTo(Kind.NOT_TRANSIENT);
    }

    @Test
    void apiExceptionsAreNeverRetried() {
        assertThat(TransientFailureClassifier.classify(new BookingConflictException()))
                .isEqualTo(Kind.NOT_TRANSIENT);
        assertThat(TransientFailureClassifier.classify(new BusinessRuleViolationException("closed")))
                .isEqualTo(Kind.NOT_TRANSIENT);
    }

    @Test
    void exhaustedRetriesAreNotRetriedAgain() {
        CannotAcquireLockException cause = new CannotAcquireLockException("timeout");

        assertThat(TransientFailureClassifier.classify(new ResourceBusyException(cause)))
                .isEqualTo(Kind.NOT_TRANSIENT);
        assertThat(TransientFailureClassifier.classify(new ConcurrentUpdateException(cause)))
                .isEqualTo(Kind.NOT_TRANSIENT);
    }

    @Test
    void integrityViolationsAreNeverRetried() {
        assertThat(TransientFailureClassifier.classify(new DataIntegrityViolationException("duplicate")))
                .isEqualTo(Kind.NOT_TRANSIENT);
    }

    @Test
    void unknownFailuresAreNotTransient() {
        assertThat(TransientFailureClassifier.classify(new IllegalStateException("bug")))
                .isEqualTo(Kind.NOT_TRANSIENT);
        assertThat(TransientFailureClassifier.classify(null)).isEqualTo(Kind.NOT_TRANSIENT);
    }

    @Test
    void isTransientMirrorsTheClassification() {
        assertThat(TransientFailureClassifier.isTransient(new CannotAcquireLockException("timeout"))).isTrue();
        assertThat(TransientFailureClassifier.isTransient(new OptimisticLockException("stale"))).isTrue();
        assertThat(TransientFailureClassifier.isTransient(new BookingConflictException())).isFalse();
    }
}