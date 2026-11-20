package com.campus.scheduling.engine.os.transaction;

import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.campus.scheduling.common.exception.ConcurrentUpdateException;
import com.campus.scheduling.common.exception.ResourceBusyException;
import com.campus.scheduling.engine.os.concurrency.LockTimeoutApplier;
import com.campus.scheduling.engine.os.concurrency.RetryPolicy;
import com.campus.scheduling.engine.os.concurrency.TransientFailureClassifier;
import com.campus.scheduling.engine.os.concurrency.TransientFailureClassifier.Kind;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * E3 transaction orchestration with retry.
 *
 * <p>Each attempt:</p>
 * <ol>
 *   <li>starts a new transaction at {@code READ_COMMITTED};</li>
 *   <li>applies the database lock timeout (PostgreSQL);</li>
 *   <li>runs the work, which acquires locks, re-reads data, checks, and writes;</li>
 *   <li>commits, or rolls back <em>all</em> changes of the attempt if anything throws.</li>
 * </ol>
 *
 * <p>Only lock contention and version conflicts are retried (see
 * {@link TransientFailureClassifier}); validation errors, booking conflicts and constraint
 * violations are rethrown immediately. When retries run out the failure becomes
 * {@link ResourceBusyException} (HTTP 503) or {@link ConcurrentUpdateException} (HTTP 409).</p>
 */
@Component
public class TransactionalExecutor {

    private static final Logger log = LoggerFactory.getLogger(TransactionalExecutor.class);

    static final String OUTCOME_METRIC = "campus.scheduling.transactions";
    static final String DURATION_METRIC = "campus.scheduling.transactions.duration";

    private final TransactionTemplate transactionTemplate;
    private final RetryPolicy retryPolicy;
    private final LockTimeoutApplier lockTimeoutApplier;
    private final MeterRegistry meterRegistry;

    public TransactionalExecutor(PlatformTransactionManager transactionManager,
                                 RetryPolicy retryPolicy,
                                 LockTimeoutApplier lockTimeoutApplier,
                                 MeterRegistry meterRegistry) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        // The re-read after acquiring a lock must see rows committed by the previous lock holder.
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.retryPolicy = retryPolicy;
        this.lockTimeoutApplier = lockTimeoutApplier;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Runs {@code work} transactionally, retrying transient concurrency failures.
     *
     * @param operation short fixed name used in logs and metrics, for example {@code "booking.create"}
     * @param work      repeatable unit of work; see the class contract
     * @return the value returned by the successful attempt
     * @throws IllegalStateException if called while a transaction is already active
     */
    public <T> T execute(String operation, Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("TransactionalExecutor.execute(\"" + operation
                    + "\") must not be called inside an existing transaction; retries need a fresh one.");
        }
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            return executeWithRetry(operation, work);
        } finally {
            sample.stop(meterRegistry.timer(DURATION_METRIC, "operation", operation));
        }
    }

    /** Variant for work without a result. */
    public void run(String operation, Runnable work) {
        execute(operation, () -> {
            work.run();
            return null;
        });
    }

    private <T> T executeWithRetry(String operation, Supplier<T> work) {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                T result = transactionTemplate.execute(status -> {
                    lockTimeoutApplier.applyToCurrentTransaction();
                    return work.get();
                });
                count(operation, "success");
                return result;
            } catch (RuntimeException ex) {
                Kind kind = TransientFailureClassifier.classify(ex);
                if (kind == Kind.NOT_TRANSIENT) {
                    count(operation, "failed");
                    throw ex;
                }
                if (!retryPolicy.hasAttemptsLeft(attempt)) {
                    count(operation, "exhausted");
                    log.warn("{} gave up after {} attempt(s): {}", operation, attempt, kind);
                    throw exhausted(kind, ex);
                }
                count(operation, "retried");
                long backoff = retryPolicy.backoffMillis(attempt);
                log.info("{} attempt {} failed ({}); retrying in {} ms", operation, attempt, kind, backoff);
                pause(backoff, ex);
            }
        }
    }

    private static RuntimeException exhausted(Kind kind, RuntimeException cause) {
        return kind == Kind.VERSION_CONFLICT
                ? new ConcurrentUpdateException(cause)
                : new ResourceBusyException(cause);
    }

    private static void pause(long millis, RuntimeException lastFailure) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            ResourceBusyException busy = new ResourceBusyException(lastFailure);
            busy.addSuppressed(interrupted);
            throw busy;
        }
    }

    private void count(String operation, String outcome) {
        meterRegistry.counter(OUTCOME_METRIC, "operation", operation, "outcome", outcome).increment();
    }
}