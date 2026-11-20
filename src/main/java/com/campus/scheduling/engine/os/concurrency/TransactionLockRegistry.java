package com.campus.scheduling.engine.os.concurrency;

import java.util.NavigableSet;
import java.util.TreeSet;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Per-transaction record of facility and booking locks (E3).
 *
 * <p>Global lock order, which prevents lock-wait cycles between transactions:
 * facilities in ascending id order, then bookings. Violating it throws
 * {@link IllegalStateException}, because it is a programming error, not a runtime condition.
 * Locks must be taken through {@link BookingLockService}; locking directly through the data
 * services bypasses this registry.</p>
 */
@Component
public class TransactionLockRegistry {

    private static final String RESOURCE_KEY = TransactionLockRegistry.class.getName() + ".HELD_LOCKS";

    /**
     * Registers a facility lock that is about to be requested.
     *
     * @throws IllegalStateException if a booking lock is already held, or a facility with a higher id
     *                               is already locked (lock-order violation), or no transaction is active
     */
    public void beforeFacilityLock(Long facilityId) {
        HeldLocks held = currentOrCreate();
        if (held.bookingLockTaken) {
            throw new IllegalStateException(
                    "Lock order violation: a facility lock was requested after a booking lock.");
        }
        if (!held.facilityIds.isEmpty()
                && !held.facilityIds.contains(facilityId)
                && facilityId < held.facilityIds.last()) {
            throw new IllegalStateException("Lock order violation: facility " + facilityId
                    + " must be locked before facility " + held.facilityIds.last() + ".");
        }
        held.facilityIds.add(facilityId);
    }

    /**
     * Registers that a booking row lock is about to be requested; no facility may be locked afterwards.
     */
    public void beforeBookingLock() {
        currentOrCreate().bookingLockTaken = true;
    }

    public boolean isFacilityLockHeld(Long facilityId) {
        Object resource = TransactionSynchronizationManager.getResource(RESOURCE_KEY);
        return resource instanceof HeldLocks held && held.facilityIds.contains(facilityId);
    }

    /**
     * @throws IllegalStateException if the current transaction does not hold the facility lock
     */
    public void requireFacilityLock(Long facilityId) {
        if (!isFacilityLockHeld(facilityId)) {
            throw new IllegalStateException("Facility " + facilityId
                    + " must be locked through BookingLockService before its bookings are inspected or changed.");
        }
    }

    private HeldLocks currentOrCreate() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Locks can only be taken inside an active transaction.");
        }
        Object resource = TransactionSynchronizationManager.getResource(RESOURCE_KEY);
        if (resource instanceof HeldLocks held) {
            return held;
        }
        HeldLocks held = new HeldLocks();
        TransactionSynchronizationManager.bindResource(RESOURCE_KEY, held);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(RESOURCE_KEY);
            }
        });
        return held;
    }

    private static final class HeldLocks {
        private final NavigableSet<Long> facilityIds = new TreeSet<>();
        private boolean bookingLockTaken;
    }
}