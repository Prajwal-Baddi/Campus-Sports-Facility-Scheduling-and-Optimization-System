package com.campus.scheduling.engine.dbms.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.query.BookingSlot;
import com.campus.scheduling.engine.dbms.query.BookingStatusCount;
import com.campus.scheduling.engine.dbms.query.CategoryBookingCount;
import com.campus.scheduling.engine.dbms.query.FacilityBookingCount;

import jakarta.persistence.LockModeType;

public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

    List<Booking> findByFacilityIdAndBookingDateAndStatusOrderByPriorityWeightDescIdAsc(
            Long facilityId, LocalDate bookingDate, BookingStatus status);

    /**
     * Specification search with user and facility loaded in the same query (no N+1).
     * The entity graph is applied to the page query only, not to the count query.
     */
    @Override
    @EntityGraph(attributePaths = {"user", "facility"})
    Page<Booking> findAll(Specification<Booking> spec, Pageable pageable);

    /** Single booking with its user and facility loaded. */
    @Query("""
            select b from Booking b
            join fetch b.user
            join fetch b.facility
            where b.id = :id
            """)
    Optional<Booking> findDetailedById(@Param("id") Long id);

    /**
     * Loads the booking with a database row lock. Must be called inside a transaction.
     * Callers that also lock the facility must lock the facility first (lock ordering).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    /**
     * Bookings in {@code statuses} that overlap the half-open interval [rangeStart, rangeEnd) on the
     * given date, excluding {@code excludedBookingId} (pass a non-existent id such as -1 to exclude none).
     * The owning user is loaded for audit and override handling.
     */
    @Query("""
            select b from Booking b
            join fetch b.user
            where b.facility.id = :facilityId
              and b.bookingDate = :bookingDate
              and b.status in :statuses
              and b.startTime < :rangeEnd
              and b.endTime > :rangeStart
              and b.id <> :excludedBookingId
            order by b.startTime asc, b.id asc
            """)
    List<Booking> findConflicting(@Param("facilityId") Long facilityId,
                                  @Param("bookingDate") LocalDate bookingDate,
                                  @Param("rangeStart") LocalTime rangeStart,
                                  @Param("rangeEnd") LocalTime rangeEnd,
                                  @Param("statuses") Collection<BookingStatus> statuses,
                                  @Param("excludedBookingId") long excludedBookingId);

    /** Same overlap rule as {@link #findConflicting}, returning only the count. */
    @Query("""
            select count(b) from Booking b
            where b.facility.id = :facilityId
              and b.bookingDate = :bookingDate
              and b.status in :statuses
              and b.startTime < :rangeEnd
              and b.endTime > :rangeStart
              and b.id <> :excludedBookingId
            """)
    long countConflicting(@Param("facilityId") Long facilityId,
                          @Param("bookingDate") LocalDate bookingDate,
                          @Param("rangeStart") LocalTime rangeStart,
                          @Param("rangeEnd") LocalTime rangeEnd,
                          @Param("statuses") Collection<BookingStatus> statuses,
                          @Param("excludedBookingId") long excludedBookingId);

    /** Occupied slots of one facility on one date, as lightweight projections. */
    @Query("""
            select new com.campus.scheduling.engine.dbms.query.BookingSlot(
                b.facility.id, b.id, b.startTime, b.endTime, b.category, b.priorityWeight)
            from Booking b
            where b.facility.id = :facilityId
              and b.bookingDate = :bookingDate
              and b.status in :statuses
            order by b.startTime asc, b.id asc
            """)
    List<BookingSlot> findSlots(@Param("facilityId") Long facilityId,
                                @Param("bookingDate") LocalDate bookingDate,
                                @Param("statuses") Collection<BookingStatus> statuses);

    /** Occupied slots of several facilities on one date in a single query (alternative-facility search). */
    @Query("""
            select new com.campus.scheduling.engine.dbms.query.BookingSlot(
                b.facility.id, b.id, b.startTime, b.endTime, b.category, b.priorityWeight)
            from Booking b
            where b.facility.id in :facilityIds
              and b.bookingDate = :bookingDate
              and b.status in :statuses
            order by b.facility.id asc, b.startTime asc, b.id asc
            """)
    List<BookingSlot> findSlotsForFacilities(@Param("facilityIds") Collection<Long> facilityIds,
                                             @Param("bookingDate") LocalDate bookingDate,
                                             @Param("statuses") Collection<BookingStatus> statuses);

    /** Number of bookings per status within an inclusive date range. */
    @Query("""
            select new com.campus.scheduling.engine.dbms.query.BookingStatusCount(b.status, count(b))
            from Booking b
            where b.bookingDate between :fromDate and :toDate
            group by b.status
            order by b.status
            """)
    List<BookingStatusCount> countByStatus(@Param("fromDate") LocalDate fromDate,
                                           @Param("toDate") LocalDate toDate);

    /** Number of bookings in {@code statuses} per facility within an inclusive date range. */
    @Query("""
            select new com.campus.scheduling.engine.dbms.query.FacilityBookingCount(f.id, f.name, count(b))
            from Booking b
            join b.facility f
            where b.bookingDate between :fromDate and :toDate
              and b.status in :statuses
            group by f.id, f.name
            order by count(b) desc, f.name asc
            """)
    List<FacilityBookingCount> countByFacility(@Param("fromDate") LocalDate fromDate,
                                               @Param("toDate") LocalDate toDate,
                                               @Param("statuses") Collection<BookingStatus> statuses);

    /** Number of bookings in {@code statuses} per category within an inclusive date range. */
    @Query("""
            select new com.campus.scheduling.engine.dbms.query.CategoryBookingCount(b.category, count(b))
            from Booking b
            where b.bookingDate between :fromDate and :toDate
              and b.status in :statuses
            group by b.category
            order by count(b) desc
            """)
    List<CategoryBookingCount> countByCategory(@Param("fromDate") LocalDate fromDate,
                                               @Param("toDate") LocalDate toDate,
                                               @Param("statuses") Collection<BookingStatus> statuses);
}