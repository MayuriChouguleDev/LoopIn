CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE SCHEMA IF NOT EXISTS core;
CREATE TABLE IF NOT EXISTS core.users (id UUID PRIMARY KEY DEFAULT gen_random_uuid(), email TEXT NOT NULL UNIQUE, display_name TEXT NOT NULL, password_hash TEXT, roles TEXT[] NOT NULL DEFAULT ARRAY['USER'], trust_score NUMERIC(5,2) NOT NULL DEFAULT 50 CHECK (trust_score BETWEEN 0 AND 100), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE IF NOT EXISTS core.communities (id UUID PRIMARY KEY DEFAULT gen_random_uuid(), name TEXT NOT NULL, slug TEXT NOT NULL UNIQUE, kind TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE IF NOT EXISTS core.community_memberships (community_id UUID NOT NULL REFERENCES core.communities(id), user_id UUID NOT NULL REFERENCES core.users(id), status TEXT NOT NULL DEFAULT 'ACTIVE', joined_at TIMESTAMPTZ NOT NULL DEFAULT now(), PRIMARY KEY (community_id, user_id));
CREATE TABLE IF NOT EXISTS core.outbox_events (id UUID PRIMARY KEY DEFAULT gen_random_uuid(), aggregate_type TEXT NOT NULL, aggregate_id UUID NOT NULL, event_type TEXT NOT NULL, schema_version INTEGER NOT NULL DEFAULT 1, payload JSONB NOT NULL, occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(), published_at TIMESTAMPTZ);
CREATE INDEX IF NOT EXISTS outbox_unpublished_idx ON core.outbox_events(occurred_at) WHERE published_at IS NULL;
