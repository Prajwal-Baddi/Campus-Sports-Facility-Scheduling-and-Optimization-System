package com.campus.scheduling.engine.dbms.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;

public interface MaintenancePeriodRepository extends JpaRepository<MaintenancePeriod, Long> {

    /** Number of maintenance windows of a facility overlapping [rangeStart, rangeEnd). */
    @Query("""
            select count(p) from MaintenancePeriod p
            where p.facility.id = :facilityId
              and p.startDateTime < :rangeEnd
              and p.endDateTime > :rangeStart
            """)
    long countOverlapping(@Param("facilityId") Long facilityId,
                          @Param("rangeStart") LocalDateTime rangeStart,
                          @Param("rangeEnd") LocalDateTime rangeEnd);

    /** Maintenance windows of a facility overlapping [rangeStart, rangeEnd), earliest first. */
    @Query("""
            select p from MaintenancePeriod p
            where p.facility.id = :facilityId
              and p.startDateTime < :rangeEnd
              and p.endDateTime > :rangeStart
            order by p.startDateTime asc
            """)
    List<MaintenancePeriod> findOverlapping(@Param("facilityId") Long facilityId,
                                            @Param("rangeStart") LocalDateTime rangeStart,
                                            @Param("rangeEnd") LocalDateTime rangeEnd);

    /** Maintenance windows of several facilities overlapping [rangeStart, rangeEnd), facility loaded. */
    @Query("""
            select p from MaintenancePeriod p
            join fetch p.facility
            where p.facility.id in :facilityIds
              and p.startDateTime < :rangeEnd
              and p.endDateTime > :rangeStart
            order by p.facility.id asc, p.startDateTime asc
            """)
    List<MaintenancePeriod> findOverlappingForFacilities(@Param("facilityIds") Collection<Long> facilityIds,
                                                         @Param("rangeStart") LocalDateTime rangeStart,
                                                         @Param("rangeEnd") LocalDateTime rangeEnd);
}