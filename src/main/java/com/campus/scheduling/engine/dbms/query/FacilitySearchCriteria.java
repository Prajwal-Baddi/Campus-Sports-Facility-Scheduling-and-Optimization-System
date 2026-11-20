package com.campus.scheduling.engine.dbms.query;

import com.campus.scheduling.common.enums.SportType;

/**
 * Optional facility filters. {@code nameContains} is a case-insensitive substring match.
 */
public record FacilitySearchCriteria(
        SportType sportType,
        Boolean active,
        Integer minCapacity,
        String nameContains) {

    public static FacilitySearchCriteria empty() {
        return new FacilitySearchCriteria(null, null, null, null);
    }

    /**
     * Criteria for the public facility list: active facilities only.
     */
    public static FacilitySearchCriteria activeOnly(SportType sportType, Integer minCapacity, String nameContains) {
        return new FacilitySearchCriteria(sportType, Boolean.TRUE, minCapacity, nameContains);
    }
}