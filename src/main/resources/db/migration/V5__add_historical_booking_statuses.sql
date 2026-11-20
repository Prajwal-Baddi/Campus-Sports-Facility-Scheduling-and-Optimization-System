-- V5: historical booking outcomes (imported or recorded after the fact).
-- COMPLETED and NO_SHOW do not block slots; active_slot_start stays NULL for them.
ALTER TABLE bookings DROP CONSTRAINT ck_bookings_status;

ALTER TABLE bookings ADD CONSTRAINT ck_bookings_status CHECK (
    status IN ('CONFIRMED', 'CANCELLED', 'DISPLACED', 'COMPLETED', 'NO_SHOW'));