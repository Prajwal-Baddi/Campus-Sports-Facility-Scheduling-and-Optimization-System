ALTER TABLE bookings DROP CONSTRAINT ck_bookings_status;
ALTER TABLE bookings ADD CONSTRAINT ck_bookings_status CHECK (
 status IN ('CONFIRMED', 'WAITLISTED', 'CANCELLED', 'DISPLACED', 'COMPLETED', 'NO_SHOW'));
CREATE INDEX ix_bookings_waitlist ON bookings (facility_id, booking_date, priority_weight DESC, id)
 WHERE status = 'WAITLISTED';
