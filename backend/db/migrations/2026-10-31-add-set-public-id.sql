ALTER TABLE sets ADD COLUMN IF NOT EXISTS public_id uuid;

UPDATE sets
SET public_id = gen_random_uuid()
WHERE public_id IS NULL;

ALTER TABLE sets ALTER COLUMN public_id SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_sets_public_id ON sets (public_id);
