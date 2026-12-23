BEGIN;
DO $$ BEGIN IF current_database()<>'loopin_demo' THEN RAISE EXCEPTION 'Demo database required'; END IF; END $$;
INSERT INTO core.users(id,email,display_name,roles,verified) VALUES
('11111111-1111-4111-8111-111111111111','user@demo.invalid','Anaya Patil',ARRAY['USER'],true),
('22222222-2222-4222-8222-222222222222','vendor@demo.invalid','Sahil Rao',ARRAY['VENDOR'],true),
('33333333-3333-4333-8333-333333333333','admin@demo.invalid','Mira Shah',ARRAY['ADMIN'],true) ON CONFLICT DO NOTHING;
INSERT INTO core.vendor_profiles VALUES ('22222222-2222-4222-8222-222222222222','Orchard Pantry','Baner',18.56,73.79,15,'APPROVED') ON CONFLICT DO NOTHING;
INSERT INTO core.communities(id,name,slug,kind,area,location,owner_id)
SELECT md5(area)::uuid,area||' neighbours',lower(area),'Neighbourhood',area,ST_Point(lon,lat,4326),'11111111-1111-4111-8111-111111111111'::uuid
FROM (VALUES ('Baner',18.56,73.79),('Kolhapur',16.70,74.24),('Mumbai',19.08,72.88),('Bengaluru',12.97,77.59)) x(area,lat,lon)
ON CONFLICT DO NOTHING;
INSERT INTO core.community_memberships(community_id,user_id,moderator) SELECT id,owner_id,true FROM core.communities WHERE owner_id IS NOT NULL ON CONFLICT DO NOTHING;
INSERT INTO trip_service.trips(id,owner_id,title,category,area,destination,departure_at,capacity)
SELECT md5(area||'market')::uuid,'22222222-2222-4222-8222-222222222222'::uuid,area||' farmers’ market run','Grocery',area,location,now()+interval '2 days',8 FROM core.communities WHERE slug in ('baner','kolhapur','mumbai','bengaluru')
ON CONFLICT(id) DO UPDATE SET departure_at=now()+interval '2 days' WHERE trips.departure_at<now()+interval '6 hours' AND trips.status='OPEN';
INSERT INTO marketplace_service.requests(id,requester_id,title,category,area,pickup_area,budget_paise)
SELECT md5(area||'fruit')::uuid,'33333333-3333-4333-8333-333333333333'::uuid,'Pick up a dozen bananas in '||area,'Grocery',area,location,9500 FROM core.communities WHERE slug in ('baner','kolhapur','mumbai','bengaluru') ON CONFLICT DO NOTHING;
INSERT INTO marketplace_service.listings(id,owner_id,title,price_paise,stock,discount,area,location,business,kind)
VALUES ('44444444-4444-4444-8444-444444444444','22222222-2222-4222-8222-222222222222','Alphonso mangoes · box of six',59000,40,15,'Baner',ST_Point(73.79,18.56,4326),'Orchard Pantry','Deal'),
('55555555-5555-4555-8555-555555555555','22222222-2222-4222-8222-222222222222','Weekend bread box',22000,15,10,'Baner',ST_Point(73.79,18.56,4326),'Orchard Pantry','Group buy') ON CONFLICT DO NOTHING;
INSERT INTO marketplace_service.notifications(id,recipient,message) SELECT md5(email)::uuid,id,'Welcome to the LoopIn sandbox. Explore the Baner market.' FROM core.users ON CONFLICT DO NOTHING;
INSERT INTO core.communities(id,name,slug,kind,area,location,owner_id)
VALUES ('a54a223f-1370-4561-a791-322455c349a4','Bluebird Tech Park','bluebird-tech','Corporate','Baner',ST_Point(73.80,18.56,4326),'22222222-2222-4222-8222-222222222222') ON CONFLICT DO NOTHING;
INSERT INTO core.community_memberships(community_id,user_id,moderator) VALUES ('a54a223f-1370-4561-a791-322455c349a4','22222222-2222-4222-8222-222222222222',true) ON CONFLICT DO NOTHING;
INSERT INTO marketplace_service.requests(id,requester_id,title,category,area,pickup_area,budget_paise)
VALUES ('126ce03c-720a-459e-9411-14429a076116','22222222-2222-4222-8222-222222222222','Collect a sealed pharmacy parcel','Pharmacy','Baner',ST_Point(73.80,18.56,4326),35000) ON CONFLICT DO NOTHING;
COMMIT;