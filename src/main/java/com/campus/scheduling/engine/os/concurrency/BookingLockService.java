package com.campus.scheduling.engine.os.concurrency;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;

import jakarta.persistence.EntityManager;

/**
 * E3 lock acquisition for booking workflows.
 *
 * <p>Strategy: the facility row is the serialization point for every change to that facility's
 * bookings (create, cancel, reschedule, displace). Concurrent transactions queue on the facility
 * lock and, once they hold it, re-read booking data, which under {@code READ COMMITTED} includes
 * everything the previous holder committed. Booking row locks add defense in depth for
 * cancel and reschedule. The optimistic {@code @Version} fields and the unique slot constraint
 * are further safety nets.</p>
 *
 * <p><b>Rule:</b> call these methods before loading any facility or booking in the transaction.
 * An entity already in the persistence context is not refreshed by a later
 * {@code SELECT ... FOR UPDATE}, so reading first could leave stale state behind the lock.</p>
 */
@Service
public class BookingLockService {

    private final EntityManager entityManager;
    private final FacilityDataService facilityDataService;
    private final BookingDataService bookingDataService;
    private final TransactionLockRegistry lockRegistry;

    public BookingLockService(EntityManager entityManager,
                              FacilityDataService facilityDataService,
                              BookingDataService bookingDataService,
                              TransactionLockRegistry lockRegistry) {
        this.entityManager = entityManager;
        this.facilityDataService = facilityDataService;
        this.bookingDataService = bookingDataService;
        this.lockRegistry = lockRegistry;
    }

    /**
     * Locks one facility row and returns its current state.
     *
     * @throws ResourceNotFoundException if the facility does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Facility lockFacility(Long facilityId) {
        lockRegistry.beforeFacilityLock(facilityId);
        return facilityDataService.lockById(facilityId);
    }

    /**
     * Locks several facilities one by one in ascending id order (duplicates are ignored).
     *
     * @return the locked facilities in ascending id order
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Facility> lockFacilities(Collection<Long> facilityIds) {
        List<Facility> locked = new ArrayList<>();
        for (Long facilityId : new TreeSet<>(facilityIds)) {
            locked.add(lockFacility(facilityId));
        }
        return locked;
    }

    /**
     * Locks a booking and its facility in the safe order: facility first, then booking.
     *
     * <p>The facility id is read with a scalar query that does not load a {@code Booking} entity.
     * The booking row is then locked and read fresh. A booking never changes facility, so the
     * final identity check only guards against an inconsistent state and is retried if it fires.</p>
     *
     * @throws ResourceNotFoundException if the booking does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LockedBooking lockBookingWithFacility(Long bookingId) {
        Long facilityId = entityManager
                .createQuery("select b.facility.id from Booking b where b.id = :id", Long.class)
                .setParameter("id", bookingId)
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));

        Facility facility = lockFacility(facilityId);

        lockRegistry.beforeBookingLock();
        Booking booking = bookingDataService.lockById(bookingId);

        if (!facilityId.equals(booking.getFacility().getId())) {
            throw new ObjectOptimisticLockingFailureException(Booking.class, bookingId);
        }
        return new LockedBooking(facility, booking);
    }
}