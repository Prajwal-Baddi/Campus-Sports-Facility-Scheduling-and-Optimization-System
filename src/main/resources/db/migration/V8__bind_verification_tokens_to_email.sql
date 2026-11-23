
-- V8: Bind email verification tokens to the address at issuance.

ALTER TABLE email_verification_tokens
ADD COLUMN email VARCHAR(255);

-- Existing tokens cannot establish verified ownership of an
-- address because their original recipient was not recorded.
-- Invalidate them before enforcing the new constraint.
UPDATE email_verification_tokens
SET consumed_at = GREATEST(
    CURRENT_TIMESTAMP,
    created_at
)
WHERE consumed_at IS NULL;

-- Existing tokens will not be used for verification.
-- Remove them so the new email requirement can be enforced.
DELETE FROM email_verification_tokens;

ALTER TABLE email_verification_tokens
ALTER COLUMN email SET NOT NULL;

ALTER TABLE email_verification_tokens
ADD CONSTRAINT ck_verification_token_email_normalized
CHECK (email = lower(btrim(email)));
