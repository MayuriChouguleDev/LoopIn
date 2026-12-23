BEGIN;
CREATE TABLE IF NOT EXISTS marketplace_service.credits(
 request_id uuid primary key references marketplace_service.requests(id),
 user_id uuid not null, points int not null check(points>0), created_at timestamptz default now());
CREATE TABLE IF NOT EXISTS marketplace_service.listings(
 id uuid primary key default gen_random_uuid(), owner_id uuid not null, title text not null,
 price_paise bigint not null check(price_paise>=0), active boolean not null default true, created_at timestamptz default now());
CREATE TABLE IF NOT EXISTS marketplace_service.outbox(
 id uuid primary key default gen_random_uuid(), request_id uuid not null, actor_id uuid not null,
 recipient uuid not null, event_type text not null, correlation_id uuid not null,
 occurred_at timestamptz default now(), published_at timestamptz, unique(request_id,event_type));
CREATE TABLE IF NOT EXISTS marketplace_service.notifications(
 id uuid primary key, recipient uuid not null, message text not null, created_at timestamptz default now());
COMMIT;