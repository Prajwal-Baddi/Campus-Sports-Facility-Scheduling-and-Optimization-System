-- V2: Indexes justified by the planned query patterns.
-- Primary keys and UNIQUE constraints already have indexes (users.email, facilities.name,
-- and bookings (facility_id, booking_date, active_slot_start)).

-- Conflict detection, availability and alternative-slot search:
--   WHERE facility_id = ? AND booking_date = ? AND status IN (...) AND start_time < ? AND end_time > ?
CREATE INDEX idx_bookings_facility_date_status
    ON bookings (facility_id, booking_date, status, start_time);

-- "My bookings" history and per-user lookups (also covers the user_id foreign key).
CREATE INDEX idx_bookings_user_date
    ON bookings (user_id, booking_date, start_time);

-- Administrative searches and scheduling summaries by date range and status.
CREATE INDEX idx_bookings_date_status
    ON bookings (booking_date, status);

-- Facility listing filtered by sport type and active flag.
CREATE INDEX idx_facilities_sport_active
    ON facilities (sport_type, active);

-- Maintenance overlap checks per facility (also covers the facility_id foreign key).
CREATE INDEX idx_maintenance_facility_range
    ON maintenance_periods (facility_id, start_date_time, end_date_time);

-- Audit log browsing: newest first, by actor, by affected record, and by action.
CREATE INDEX idx_audit_logs_occurred_at
    ON audit_logs (occurred_at);

CREATE INDEX idx_audit_logs_actor
    ON audit_logs (actor_id, occurred_at);

CREATE INDEX idx_audit_logs_entity
    ON audit_logs (entity_type, entity_id);

CREATE INDEX idx_audit_logs_action
    ON audit_logs (action, occurred_at);