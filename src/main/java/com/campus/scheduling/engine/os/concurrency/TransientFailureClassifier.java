package com.campus.scheduling.engine.os.concurrency;

import java.sql.SQLException;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

import com.campus.scheduling.common.exception.ApiException;

/**
 * Classifies failures raised while running a transactional unit of work.
 *
 * <p>Permanent failures (every {@link ApiException}, integrity violations) are never retried,
 * so a validation error or a genuine booking conflict is reported immediately.</p>
 */
public final class TransientFailureClassifier {

    /** Category of a failure. */
    public enum Kind {
        /** Deadlock victim, lock timeout or serialization failure; a retry may succeed. */
        LOCK_CONTENTION,
        /** Optimistic version check failed; a retry re-reads fresh data and may succeed. */
        VERSION_CONFLICT,
        /** Permanent or unknown failure; do not retry. */
        NOT_TRANSIENT
    }

    private static final int MAX_DEPTH = 15;
    private static final Set<String> LOCK_CONTENTION_SQL_STATES = Set.of("40001", "40P01", "55P03", "HYT00");

    private TransientFailureClassifier() {
    }

    public static Kind classify(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
            if (current instanceof ApiException || current instanceof DataIntegrityViolationException) {
                return Kind.NOT_TRANSIENT;
            }
            if (current instanceof PessimisticLockingFailureException
                    || current instanceof jakarta.persistence.PessimisticLockException
                    || current instanceof jakarta.persistence.LockTimeoutException) {
                return Kind.LOCK_CONTENTION;
            }
            if (current instanceof OptimisticLockingFailureException
                    || current instanceof jakarta.persistence.OptimisticLockException) {
                return Kind.VERSION_CONFLICT;
            }
            if (current instanceof SQLException sql
                    && sql.getSQLState() != null
                    && LOCK_CONTENTION_SQL_STATES.contains(sql.getSQLState())) {
                return Kind.LOCK_CONTENTION;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return Kind.NOT_TRANSIENT;
    }

    public static boolean isTransient(Throwable error) {
        return classify(error) != Kind.NOT_TRANSIENT;
    }
}