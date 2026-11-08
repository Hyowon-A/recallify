ALTER TABLE users
    ADD COLUMN IF NOT EXISTS generation_count integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS generation_month date;
