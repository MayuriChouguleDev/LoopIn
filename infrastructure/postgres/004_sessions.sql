BEGIN;
CREATE TABLE IF NOT EXISTS core.sessions (
 token_hash text PRIMARY KEY, user_id uuid NOT NULL REFERENCES core.users(id),
 expires_at timestamptz NOT NULL
);
CREATE TABLE IF NOT EXISTS trip_service.members (
 trip_id uuid REFERENCES trip_service.trips(id), user_id uuid NOT NULL,
 PRIMARY KEY(trip_id,user_id)
);
ALTER TABLE trip_service.trips ADD COLUMN IF NOT EXISTS area text, ADD COLUMN IF NOT EXISTS detail text;
ALTER TABLE marketplace_service.requests ADD COLUMN IF NOT EXISTS area text, ADD COLUMN IF NOT EXISTS detail text;
CREATE INDEX IF NOT EXISTS pickup_geo ON marketplace_service.requests USING gist(pickup_area);
COMMIT;