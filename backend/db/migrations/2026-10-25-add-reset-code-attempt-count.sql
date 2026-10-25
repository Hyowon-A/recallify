ALTER TABLE password_reset_codes
    ADD COLUMN IF NOT EXISTS failed_attempts integer NOT NULL DEFAULT 0;
