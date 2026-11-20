-- V6: enforce normalized email addresses at the database level.
ALTER TABLE users ADD CONSTRAINT ck_users_email_normalized
CHECK (email = lower(btrim(email)));
