package com.campus.scheduling.engine.os.concurrency;

import java.util.Locale;

import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManager;

/**
 * Applies a lock-wait timeout to the current transaction.
 *
 * <p><b>Database-specific:</b> only PostgreSQL is supported. Hibernate's PostgreSQL dialect
 * ignores per-query lock timeouts, so this component issues
 * {@code set_config('lock_timeout', ..., true)}, which is equivalent to {@code SET LOCAL} and
 * ends with the transaction. On any other database this is a no-op, and lock waits are bounded
 * only by {@code spring.transaction.default-timeout}.</p>
 */
@Component
public class LockTimeoutApplier {

    private final EntityManager entityManager;
    private final ConcurrencyProperties properties;
    private volatile Boolean postgres;

    public LockTimeoutApplier(EntityManager entityManager, ConcurrencyProperties properties) {
        this.entityManager = entityManager;
        this.properties = properties;
    }

    /**
     * Must be called inside an active transaction, before the first lock is requested.
     */
    public void applyToCurrentTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A lock timeout can only be applied inside an active transaction.");
        }
        if (properties.lockTimeoutMs() <= 0 || !isPostgres()) {
            return;
        }
        entityManager
                .createNativeQuery("select set_config('lock_timeout', cast(:value as text), true)")
                .setParameter("value", properties.lockTimeoutMs() + "ms")
                .getSingleResult();
    }

    private boolean isPostgres() {
        Boolean cached = postgres;
        if (cached == null) {
            String product = entityManager.unwrap(Session.class)
                    .doReturningWork(connection -> connection.getMetaData().getDatabaseProductName());
            cached = product != null && product.toLowerCase(Locale.ROOT).contains("postgres");
            postgres = cached;
        }
        return cached;
    }
}