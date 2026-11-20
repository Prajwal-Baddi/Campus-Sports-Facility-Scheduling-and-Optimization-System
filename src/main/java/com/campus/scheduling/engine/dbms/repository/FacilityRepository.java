package com.campus.scheduling.engine.dbms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.Facility;

import jakarta.persistence.LockModeType;

public interface FacilityRepository extends JpaRepository<Facility, Long>, JpaSpecificationExecutor<Facility> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /**
     * Loads the facility with a database row lock ({@code SELECT ... FOR UPDATE}). This is the
     * serialization point for all booking changes on a facility (E3). It must be called inside
     * a transaction; the lock is held until that transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Facility f where f.id = :id")
    Optional<Facility> findByIdForUpdate(@Param("id") Long id);

    /**
     * Active facilities of the same sport that can host at least {@code minCapacity} participants,
     * excluding the originally requested facility. Closest capacity fit first.
     */
    @Query("""
            select f from Facility f
            where f.active = true
              and f.sportType = :sportType
              and f.capacity >= :minCapacity
              and f.id <> :excludedFacilityId
            order by f.capacity asc, f.id asc
            """)
    List<Facility> findAlternativeCandidates(@Param("sportType") SportType sportType,
                                             @Param("minCapacity") int minCapacity,
                                             @Param("excludedFacilityId") Long excludedFacilityId);
}