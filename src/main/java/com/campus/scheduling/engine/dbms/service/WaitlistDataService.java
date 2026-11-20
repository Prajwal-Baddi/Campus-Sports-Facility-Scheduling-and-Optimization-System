package com.campus.scheduling.engine.dbms.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;

@Repository
public class WaitlistDataService {

    public record Entry(long id, long facilityId, LocalDate date, LocalTime startTime,
                        LocalTime endTime, int participantCount, BookingCategory category,
                        String purpose, Long promotedBookingId) {
        public SchedulingRequest request(long userId, Role role) {
            return new SchedulingRequest(userId, role, facilityId, date, startTime, endTime,
                    participantCount, category, purpose, false, null, null);
        }
    }

    public record Candidate(Entry entry, long userId, Role role) {
    }

    private static final RowMapper<Entry> ENTRY = (row, index) -> new Entry(
            row.getLong("id"), row.getLong("facility_id"), row.getObject("booking_date", LocalDate.class),
            row.getObject("start_time", LocalTime.class), row.getObject("end_time", LocalTime.class),
            row.getInt("participant_count"), BookingCategory.valueOf(row.getString("category")),
            row.getString("purpose"), row.getObject("promoted_booking_id", Long.class));

    private final JdbcTemplate jdbc;

    public WaitlistDataService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Joining, leaving and promoting all share the booking workflow's facility lock.
    public Optional<Entry> pending(SchedulingRequest request) {
        return jdbc.query("""
                SELECT * FROM booking_waitlist
                WHERE user_id = ? AND facility_id = ? AND booking_date = ?
                  AND start_time = ? AND end_time = ? AND promoted_booking_id IS NULL
                """, ENTRY, request.requesterId(), request.facilityId(), request.date(),
                request.startTime(), request.endTime()).stream().findFirst();
    }

    public Entry add(SchedulingRequest request) {
        jdbc.update("""
                INSERT INTO booking_waitlist
                    (user_id, facility_id, booking_date, start_time, end_time, participant_count, category, purpose)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, request.requesterId(), request.facilityId(), request.date(), request.startTime(),
                request.endTime(), request.participantCount(), request.category().name(), request.purpose());
        return pending(request).orElseThrow();
    }

    public List<Entry> mine(long userId) {
        return jdbc.query("SELECT * FROM booking_waitlist WHERE user_id = ? ORDER BY id DESC", ENTRY, userId);
    }

    public Optional<Entry> owned(long id, long userId) {
        return jdbc.query("SELECT * FROM booking_waitlist WHERE id = ? AND user_id = ?", ENTRY, id, userId)
                .stream().findFirst();
    }

    public boolean removePending(long id, long userId) {
        return jdbc.update("""
                DELETE FROM booking_waitlist WHERE id = ? AND user_id = ? AND promoted_booking_id IS NULL
                """, id, userId) > 0;
    }

    public List<Candidate> candidates(long facilityId, LocalDate date, LocalTime start, LocalTime end) {
        return jdbc.query("""
                SELECT w.*, u.role FROM booking_waitlist w JOIN users u ON u.id = w.user_id
                WHERE w.facility_id = ? AND w.booking_date = ? AND w.start_time < ? AND w.end_time > ?
                  AND w.promoted_booking_id IS NULL AND u.active = TRUE
                ORDER BY CASE WHEN LOWER(u.email) LIKE '%@kletech.ac.in' THEN 0 ELSE 1 END, w.id
                """, (row, index) -> new Candidate(ENTRY.mapRow(row, index), row.getLong("user_id"),
                Role.valueOf(row.getString("role"))), facilityId, date, end, start);
    }

    public void markPromoted(long id, long bookingId) {
        jdbc.update("UPDATE booking_waitlist SET promoted_booking_id = ? WHERE id = ?", bookingId, id);
    }
}
