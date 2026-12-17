-- Existing faculty assignments require review before they grant extra permissions.
ALTER TABLE users ADD COLUMN faculty_approved BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD CONSTRAINT ck_users_faculty_approval
    CHECK (NOT faculty_approved OR role = 'FACULTY_STAFF');

ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_action;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_action CHECK (action IN (
    'USER_REGISTERED', 'FACULTY_ACCESS_CHANGED', 'FACILITY_CREATED', 'FACILITY_UPDATED',
    'MAINTENANCE_SCHEDULED', 'BOOKING_CREATED', 'BOOKING_CANCELLED', 'BOOKING_RESCHEDULED',
    'BOOKING_DISPLACED', 'BOOKING_REJECTED', 'PRIORITY_OVERRIDE', 'ALLOCATION_DECISION'
));
