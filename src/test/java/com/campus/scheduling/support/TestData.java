package com.campus.scheduling.support;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import org.springframework.test.util.ReflectionTestUtils;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.daa.model.TimeInterval;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;

/**
 * Fixtures shared by the unit tests. All times are campus-local; the clock runs in UTC.
 */
public final class TestData {

    /** The fixed "current" moment used by every test clock: Monday 2026-11-02 09:00. */
    public static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 9, 0);
    public static final LocalDate TODAY = NOW.toLocalDate();
    public static final LocalDate TOMORROW = TODAY.plusDays(1);

    private TestData() {
    }

    // ------------------------------------------------------------------ time helpers

    /** @param hhmm time in {@code HH:mm} form with a two-digit hour, for example {@code "09:30"} */
    public static LocalTime t(String hhmm) {
        return LocalTime.parse(hhmm);
    }

    public static TimeInterval iv(String start, String end) {
        return new TimeInterval(t(start), t(end));
    }

    public static Clock clockAt(LocalDateTime moment) {
        return Clock.fixed(moment.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    public static Clock clock() {
        return clockAt(NOW);
    }

    // ------------------------------------------------------------------ configuration

    public static SchedulingProperties.OverridePolicy overridePolicy() {
        return new SchedulingProperties.OverridePolicy(
                true, Set.of(Role.INSTITUTIONAL_ADMIN, Role.SYSTEM_ADMIN), 20, 3, 120);
    }

    /** Defaults matching {@code application.yml}: 30-minute grid, 30 to 180 minutes, 30 days ahead. */
    public static SchedulingProperties properties() {
        return build(30, 30, 180, 30, overridePolicy());
    }

    public static SchedulingProperties properties(SchedulingProperties.OverridePolicy override) {
        return build(30, 30, 180, 30, override);
    }

    public static SchedulingProperties properties(int granularityMinutes, int minDurationMinutes,
                                                  int maxDurationMinutes, int maxAdvanceDays) {
        return build(granularityMinutes, minDurationMinutes, maxDurationMinutes, maxAdvanceDays, overridePolicy());
    }

    private static SchedulingProperties build(int granularity, int minDuration, int maxDuration,
                                              int advanceDays, SchedulingProperties.OverridePolicy override) {
        return new SchedulingProperties(
                "UTC", granularity, minDuration, maxDuration, advanceDays,
                new SchedulingProperties.Alternatives(5, 180, 3),
                new SchedulingProperties.Priority(Map.of(
                        BookingCategory.STUDENT, 10,
                        BookingCategory.FACULTY_STAFF, 20,
                        BookingCategory.INSTITUTIONAL_EVENT, 30,
                        BookingCategory.OTHERS, 5)),
                override);
    }

    // ------------------------------------------------------------------ entities

    public static User user(long id, Role role) {
        User user = new User("User " + id, "user" + id + "@campus.test", "{noop}hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    public static Facility facility(long id, String name, SportType sport, String location, int capacity,
                                    String opening, String closing) {
        Facility facility = new Facility(name, sport, location, capacity, t(opening), t(closing), null);
        ReflectionTestUtils.setField(facility, "id", id);
        return facility;
    }

    public static Booking booking(long id, User owner, Facility facility, LocalDate date, String start,
                                  String end, BookingCategory category, int priorityWeight) {
        Booking booking = new Booking(owner, facility, date, t(start), t(end), 4, category,
                priorityWeight, "CATEGORY_WEIGHTS:" + category.name(), null);
        ReflectionTestUtils.setField(booking, "id", id);
        return booking;
    }

    // ------------------------------------------------------------------ requests

    public static SchedulingRequest request(Role role, BookingCategory category, LocalDate date,
                                            String start, String end, int participants) {
        return new SchedulingRequest(1L, role, 1L, date, t(start), t(end), participants, category,
                null, false, null, null);
    }

    public static SchedulingRequest overrideRequest(Role role, BookingCategory category, LocalDate date,
                                                    String start, String end, int participants, String reason) {
        return new SchedulingRequest(1L, role, 1L, date, t(start), t(end), participants, category,
                null, true, reason, null);
    }
}