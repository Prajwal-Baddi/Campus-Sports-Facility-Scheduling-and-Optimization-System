package com.campus.scheduling.engine.daa.model;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;

/**
 * E2 settings bound from {@code app.scheduling.*}. All values are validated when the application
 * starts, so a misconfiguration fails fast.
 *
 * @param timeZone                  IANA zone id of the campus; blank means the server default zone
 * @param slotGranularityMinutes    booking times must fall on multiples of this many minutes
 * @param minBookingDurationMinutes shortest allowed booking
 * @param maxBookingDurationMinutes longest allowed booking
 * @param maxAdvanceBookingDays     how many days ahead a booking may be made
 * @param alternatives              alternative-search limits
 * @param priority                  category priority weights
 * @param override                  priority-override policy
 */
@ConfigurationProperties(prefix = "app.scheduling")
public record SchedulingProperties(
        @DefaultValue("") String timeZone,
        @DefaultValue("30") int slotGranularityMinutes,
        @DefaultValue("30") int minBookingDurationMinutes,
        @DefaultValue("180") int maxBookingDurationMinutes,
        @DefaultValue("30") int maxAdvanceBookingDays,
        @DefaultValue Alternatives alternatives,
        Priority priority,
        OverridePolicy override) {

    public SchedulingProperties {
        timeZone = timeZone == null ? "" : timeZone.trim();
        if (!timeZone.isEmpty()) {
            try {
                ZoneId.of(timeZone);
            } catch (DateTimeException ex) {
                throw new IllegalArgumentException("app.scheduling.time-zone is not a valid zone id: " + timeZone);
            }
        }
        if (slotGranularityMinutes < 1 || 1440 % slotGranularityMinutes != 0) {
            throw new IllegalArgumentException(
                    "app.scheduling.slot-granularity-minutes must be a positive divisor of 1440");
        }
        if (minBookingDurationMinutes < slotGranularityMinutes
                || minBookingDurationMinutes % slotGranularityMinutes != 0) {
            throw new IllegalArgumentException(
                    "app.scheduling.min-booking-duration-minutes must be a positive multiple of the slot granularity");
        }
        if (maxBookingDurationMinutes < minBookingDurationMinutes
                || maxBookingDurationMinutes % slotGranularityMinutes != 0) {
            throw new IllegalArgumentException(
                    "app.scheduling.max-booking-duration-minutes must be a multiple of the slot granularity "
                            + "and not smaller than the minimum duration");
        }
        if (maxAdvanceBookingDays < 0) {
            throw new IllegalArgumentException("app.scheduling.max-advance-booking-days must not be negative");
        }
        if (alternatives == null) {
            alternatives = new Alternatives(5, 180, 3);
        }
        if (priority == null) {
            throw new IllegalArgumentException("app.scheduling.priority.category-weights must be configured");
        }
        if (override == null) {
            throw new IllegalArgumentException("app.scheduling.override must be configured");
        }
    }

    /**
     * @return the campus time zone: the configured zone, or the server default if none is configured
     */
    public ZoneId zoneId() {
        return timeZone.isEmpty() ? ZoneId.systemDefault() : ZoneId.of(timeZone);
    }

    /**
     * Limits for alternative-slot and alternative-facility searches.
     *
     * @param maxResults               maximum alternatives returned
     * @param timeSearchRadiusMinutes  how far from the requested start a different time may be proposed
     * @param maxAlternativeFacilities maximum other facilities examined for alternatives
     */
    public record Alternatives(
            @DefaultValue("5") int maxResults,
            @DefaultValue("180") int timeSearchRadiusMinutes,
            @DefaultValue("3") int maxAlternativeFacilities) {

        public Alternatives {
            if (maxResults < 1) {
                throw new IllegalArgumentException("app.scheduling.alternatives.max-results must be at least 1");
            }
            if (timeSearchRadiusMinutes < 0) {
                throw new IllegalArgumentException(
                        "app.scheduling.alternatives.time-search-radius-minutes must not be negative");
            }
            if (maxAlternativeFacilities < 0) {
                throw new IllegalArgumentException(
                        "app.scheduling.alternatives.max-alternative-facilities must not be negative");
            }
        }
    }

    /**
     * Priority weights per booking category. A higher weight wins a contested slot.
     *
     * @param categoryWeights weight for every {@link BookingCategory}
     */
    public record Priority(Map<BookingCategory, Integer> categoryWeights) {

        public Priority {
            if (categoryWeights == null) {
                throw new IllegalArgumentException("app.scheduling.priority.category-weights must be configured");
            }
            EnumMap<BookingCategory, Integer> copy = new EnumMap<>(BookingCategory.class);
            copy.putAll(categoryWeights);
            for (BookingCategory category : BookingCategory.values()) {
                Integer weight = copy.get(category);
                if (weight == null || weight < 0) {
                    throw new IllegalArgumentException(
                            "app.scheduling.priority.category-weights needs a non-negative weight for " + category);
                }
            }
            if (copy.get(BookingCategory.OTHERS) == Integer.MAX_VALUE) {
                throw new IllegalArgumentException("OTHERS priority weight must leave room for the institutional bonus");
            }
            categoryWeights = Collections.unmodifiableMap(copy);
        }

        public int weightOf(BookingCategory category) {
            return categoryWeights.get(category);
        }
    }

    /**
     * Policy for priority overrides: when a higher-priority request may displace confirmed bookings.
     *
     * @param enabled             master switch; when false no override is ever allowed
     * @param allowedRoles        roles that may request an override (faculty/staff and administrative roles only)
     * @param minReasonLength     minimum length of the written justification
     * @param maxDisplacedBookings maximum number of bookings one override may displace
     * @param minNoticeMinutes    minimum notice before the displaced booking starts
     */
    public record OverridePolicy(
            @DefaultValue("true") boolean enabled,
            Set<Role> allowedRoles,
            @DefaultValue("20") int minReasonLength,
            @DefaultValue("3") int maxDisplacedBookings,
            @DefaultValue("120") int minNoticeMinutes) {

        public OverridePolicy {
            Set<Role> roles = allowedRoles == null ? Set.<Role>of() : allowedRoles;
            for (Role role : roles) {
                if (!role.isAdmin() && role != Role.FACULTY_STAFF) {
                    throw new IllegalArgumentException(
                            "app.scheduling.override.allowed-roles may only contain faculty/staff or administrative roles, not " + role);
                }
            }
            allowedRoles = roles.isEmpty()
                    ? Set.of()
                    : Collections.unmodifiableSet(EnumSet.copyOf(roles));
            if (minReasonLength < 1 || minReasonLength > 500) {
                throw new IllegalArgumentException(
                        "app.scheduling.override.min-reason-length must be between 1 and 500");
            }
            if (maxDisplacedBookings < 1) {
                throw new IllegalArgumentException(
                        "app.scheduling.override.max-displaced-bookings must be at least 1");
            }
            if (minNoticeMinutes < 0) {
                throw new IllegalArgumentException("app.scheduling.override.min-notice-minutes must not be negative");
            }
        }

        public boolean isRoleAllowed(Role role) {
            return enabled && role != null && allowedRoles.contains(role);
        }
    }
}