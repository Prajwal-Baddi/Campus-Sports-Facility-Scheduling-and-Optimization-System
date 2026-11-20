package com.campus.scheduling.engine.os.concurrency;

import java.util.List;

import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.MaintenancePeriod;

/**
 * State of a requested slot as seen under the facility lock.
 *
 * <p>When the facility is inactive, the slot is outside operating hours, or maintenance overlaps,
 * the conflict list is left empty because no override could make the slot bookable.</p>
 *
 * @param facilityActive       whether the facility accepts bookings
 * @param withinOperatingHours whether the interval lies inside the facility's operating hours
 * @param maintenanceOverlaps  maintenance windows overlapping the interval
 * @param conflicts            blocking bookings overlapping the interval (owner loaded)
 */
public record SlotInspection(
        boolean facilityActive,
        boolean withinOperatingHours,
        List<MaintenancePeriod> maintenanceOverlaps,
        List<Booking> conflicts) {

    public SlotInspection {
        maintenanceOverlaps = List.copyOf(maintenanceOverlaps);
        conflicts = List.copyOf(conflicts);
    }

    /** @return true if the slot cannot be booked regardless of priority */
    public boolean hasRuleViolation() {
        return !facilityActive || !withinOperatingHours || !maintenanceOverlaps.isEmpty();
    }

    public boolean hasConflicts() {
        return !conflicts.isEmpty();
    }

    /** @return true if the slot can be booked as-is */
    public boolean isFree() {
        return !hasRuleViolation() && !hasConflicts();
    }

    /**
     * @return a client-safe description of the first rule violation, or {@code null} if there is none
     */
    public String ruleViolationMessage() {
        if (!facilityActive) {
            return "The facility is not currently available for booking.";
        }
        if (!withinOperatingHours) {
            return "The requested time is outside the facility's operating hours.";
        }
        if (!maintenanceOverlaps.isEmpty()) {
            return "The facility is under maintenance during the requested time.";
        }
        return null;
    }
}