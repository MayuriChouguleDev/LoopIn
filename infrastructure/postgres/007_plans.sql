BEGIN;
CREATE TABLE IF NOT EXISTS core.demo_plans (
 user_id UUID PRIMARY KEY REFERENCES core.users(id),
 source TEXT NOT NULL, expires_at TIMESTAMPTZ NOT NULL);
CREATE TABLE IF NOT EXISTS core.test_orders (
 provider_order TEXT PRIMARY KEY, user_id UUID NOT NULL REFERENCES core.users(id),
 amount_paise BIGINT NOT NULL CHECK(amount_paise=9900),
 created_at TIMESTAMPTZ DEFAULT now(), payment TEXT UNIQUE);
COMMIT;