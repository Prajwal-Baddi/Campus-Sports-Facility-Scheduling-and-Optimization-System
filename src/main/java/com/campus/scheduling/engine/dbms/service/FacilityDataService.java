package com.campus.scheduling.engine.dbms.service;

import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.common.exception.DuplicateResourceException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.query.FacilitySearchCriteria;
import com.campus.scheduling.engine.dbms.query.FacilitySpecifications;
import com.campus.scheduling.engine.dbms.repository.FacilityRepository;

/**
 * E4 data access for facilities, including the facility-row locks used by E3.
 */
@Service
@Transactional(readOnly = true)
public class FacilityDataService {

    private static final String NAME_CONSTRAINT = "uq_facilities_name";
    private static final String DUPLICATE_NAME_MESSAGE = "A facility with this name already exists.";

    private final FacilityRepository facilityRepository;

    public FacilityDataService(FacilityRepository facilityRepository) {
        this.facilityRepository = facilityRepository;
    }

    public Facility getById(Long id) {
        return facilityRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Facility", id));
    }

    public Page<Facility> search(FacilitySearchCriteria criteria, Pageable pageable) {
        return facilityRepository.findAll(FacilitySpecifications.matching(criteria), pageable);
    }

    /**
     * Active facilities of the same sport with enough capacity, excluding the requested facility,
     * closest capacity fit first.
     */
    public List<Facility> findAlternativeCandidates(SportType sportType, int minCapacity, Long excludedFacilityId) {
        return facilityRepository.findAlternativeCandidates(sportType, minCapacity, excludedFacilityId);
    }

    /**
     * Loads the facility and takes a row lock until the surrounding transaction ends (E3).
     * Requires an active transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Facility lockById(Long id) {
        return facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility", id));
    }

    /**
     * Locks several facilities one by one in ascending id order, so that two transactions locking
     * overlapping sets can never wait on each other in a cycle (deadlock avoidance).
     * Requires an active transaction.
     *
     * @return the locked facilities in ascending id order
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Facility> lockAllInIdOrder(Collection<Long> ids) {
        return new TreeSet<>(ids).stream().map(this::lockById).toList();
    }

    @Transactional
    public Facility create(String name, SportType sportType, String location, int capacity,
                           LocalTime openingTime, LocalTime closingTime, String restrictions) {
        String cleanName = requireText(name, "Facility name");
        String cleanLocation = requireText(location, "Facility location");
        validateCapacity(capacity);
        validateOperatingWindow(openingTime, closingTime);
        if (sportType == null) {
            throw new InvalidRequestException("Sport type is required.");
        }
        if (facilityRepository.existsByNameIgnoreCase(cleanName)) {
            throw new DuplicateResourceException(DUPLICATE_NAME_MESSAGE);
        }
        Facility facility = new Facility(cleanName, sportType, cleanLocation, capacity,
                openingTime, closingTime, blankToNull(restrictions));
        return saveTranslatingDuplicates(facility);
    }

    /**
     * Applies a partial update under the facility row lock.
     */
    @Transactional
    public Facility update(Long id, FacilityUpdate changes) {
        Facility facility = facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility", id));

        String newName = changes.name() != null ? requireText(changes.name(), "Facility name") : facility.getName();
        String newLocation = changes.location() != null
                ? requireText(changes.location(), "Facility location") : facility.getLocation();
        int newCapacity = changes.capacity() != null ? changes.capacity() : facility.getCapacity();
        LocalTime newOpening = changes.openingTime() != null ? changes.openingTime() : facility.getOpeningTime();
        LocalTime newClosing = changes.closingTime() != null ? changes.closingTime() : facility.getClosingTime();

        validateCapacity(newCapacity);
        validateOperatingWindow(newOpening, newClosing);
        if (changes.name() != null && facilityRepository.existsByNameIgnoreCaseAndIdNot(newName, id)) {
            throw new DuplicateResourceException(DUPLICATE_NAME_MESSAGE);
        }

        facility.setName(newName);
        facility.setLocation(newLocation);
        facility.setCapacity(newCapacity);
        facility.setOpeningTime(newOpening);
        facility.setClosingTime(newClosing);
        if (changes.sportType() != null) {
            facility.setSportType(changes.sportType());
        }
        if (changes.active() != null) {
            facility.setActive(changes.active());
        }
        if (changes.restrictions() != null) {
            facility.setRestrictions(blankToNull(changes.restrictions()));
        }
        return saveTranslatingDuplicates(facility);
    }

    private Facility saveTranslatingDuplicates(Facility facility) {
        try {
            return facilityRepository.saveAndFlush(facility);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.involves(ex, NAME_CONSTRAINT)) {
                throw new DuplicateResourceException(DUPLICATE_NAME_MESSAGE);
            }
            throw ex;
        }
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException(label + " must not be blank.");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static void validateCapacity(int capacity) {
        if (capacity < 1) {
            throw new InvalidRequestException("Capacity must be at least 1.");
        }
    }

    private static void validateOperatingWindow(LocalTime opening, LocalTime closing) {
        if (opening == null || closing == null) {
            throw new InvalidRequestException("Opening and closing times are required.");
        }
        if (!opening.isBefore(closing)) {
            throw new InvalidRequestException("Opening time must be before closing time.");
        }
    }
}