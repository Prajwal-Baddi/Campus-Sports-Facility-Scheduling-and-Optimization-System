package com.campus.scheduling.engine.dbms.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.query.BookingSearchCriteria;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.dbms.query.BookingSpecifications;
import com.campus.scheduling.engine.dbms.query.BookingStatusCount;
import com.campus.scheduling.engine.dbms.query.CategoryBookingCount;
import com.campus.scheduling.engine.dbms.query.FacilityBookingCount;
import com.campus.scheduling.engine.dbms.repository.BookingRepository;

/**
 * E4 data access for bookings.
 *
 * <p>Only {@link BookingStatus#blockingStatuses()} (currently {@code CONFIRMED}) occupy a slot.
 * Intervals are half-open, so adjacent bookings never conflict.</p>
 */
@Service
@Transactional(readOnly = true)
public class BookingDataService {

    /** Booking ids are always positive, so this value excludes nothing from conflict queries. */
    private static final long NO_EXCLUDED_BOOKING = -1L;

    private static final String ACTIVE_SLOT_CONSTRAINT = "uq_bookings_active_slot";

    private final BookingRepository bookingRepository;

    public BookingDataService(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    /** Booking with its user and facility loaded. */
    public Booking getDetailedById(Long id) {
        return bookingRepository.findDetailedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
    }

    /**
     * Loads the booking with a database row lock until the surrounding transaction ends.
     * Requires an active transaction. When the facility is also locked, lock the facility first.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Booking lockById(Long id) {
        return bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
    }

    /**
     * Blocking bookings that overlap the half-open interval [start, end) on {@code date}.
     *
     * @param excludedBookingId booking to ignore (the one being rescheduled), or {@code null}
     */
    public List<Booking> findConflicts(Long facilityId, LocalDate date, LocalTime start, LocalTime end,
                                       Long excludedBookingId) {
        return bookingRepository.findConflicting(facilityId, date, start, end,
                BookingStatus.blockingStatuses(), excludedOrNone(excludedBookingId));
    }

    /**
     * @return true if at least one blocking booking overlaps [start, end) on {@code date}
     */
    public boolean hasConflict(Long facilityId, LocalDate date, LocalTime start, LocalTime end,
                               Long excludedBookingId) {
        return bookingRepository.countConflicting(facilityId, date, start, end,
                BookingStatus.blockingStatuses(), excludedOrNone(excludedBookingId)) > 0;
    }

    /** Occupied slots of one facility on one date, earliest first. */
    public List<BookingSlot> findActiveSlots(Long facilityId, LocalDate date) {
        return bookingRepository.findSlots(facilityId, date, BookingStatus.blockingStatuses());
    }

    /** Occupied slots of several facilities on one date in a single query. */
    public List<BookingSlot> findActiveSlotsForFacilities(Collection<Long> facilityIds, LocalDate date) {
        if (facilityIds == null || facilityIds.isEmpty()) {
            return List.of();
        }
        return bookingRepository.findSlotsForFacilities(facilityIds, date, BookingStatus.blockingStatuses());
    }

    /**
     * Paged search with user and facility loaded. Callers must restrict sortable properties.
     */
    public Page<Booking> search(BookingSearchCriteria criteria, Pageable pageable) {
        return bookingRepository.findAll(BookingSpecifications.matching(criteria), pageable);
    }

    /**
     * Persists a new booking or flushes changes to a managed one, so database constraints are
     * checked inside the caller's transaction rather than at commit time.
     *
     * @throws BookingConflictException if the database-level slot constraint rejects the booking
     */
    @Transactional
    public Booking save(Booking booking) {
        try {
            return bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.involves(ex, ACTIVE_SLOT_CONSTRAINT)) {
                throw new BookingConflictException();
            }
            throw ex;
        }
    }

    /** Number of bookings per status within an inclusive date range. */
    public List<BookingStatusCount> countByStatus(LocalDate fromDate, LocalDate toDate) {
        return bookingRepository.countByStatus(fromDate, toDate);
    }

    /** Number of confirmed bookings per facility within an inclusive date range. */
    public List<FacilityBookingCount> countConfirmedByFacility(LocalDate fromDate, LocalDate toDate) {
        return bookingRepository.countByFacility(fromDate, toDate, BookingStatus.blockingStatuses());
    }

    /** Number of confirmed bookings per category within an inclusive date range. */
    public List<CategoryBookingCount> countConfirmedByCategory(LocalDate fromDate, LocalDate toDate) {
        return bookingRepository.countByCategory(fromDate, toDate, BookingStatus.blockingStatuses());
    }

    private static long excludedOrNone(Long excludedBookingId) {
        return excludedBookingId == null ? NO_EXCLUDED_BOOKING : excludedBookingId;
    }
}