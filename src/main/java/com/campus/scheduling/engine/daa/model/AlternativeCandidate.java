package com.campus.scheduling.engine.daa.model;

/**
 * A free slot on some facility, before ranking.
 */
public record AlternativeCandidate(
        Long facilityId,
        String facilityName,
        String location,
        int capacity,
        String restrictions,
        TimeInterval interval) {
}