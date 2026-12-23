# LoopIn Advanced traceability · 23 December 2026

Pass refers to the named case on local Docker. Source review indicates no full runtime assertion. For exact scenarios see [QA](QA_REPORT.md). React components are under frontend/src. Java class names identify the owning backend module. The advanced migrations are infrastructure/postgres/008_advanced.sql and 009_files.sql.

|Requirement|Implementation location|Frontend status|Backend status|Database status|Test result|Remaining issue|
|---|---|---|---|---|---|---|
|Build, lockfile, Python environment, four Maven modules|frontend/package-lock.json, matching-service, backend|Built|Built|Migrations applied|Build passed|Hosted CI pending|
|Compose, secrets, environment, health, data preservation|start.py, demo.yml, docker-compose.yml|Nginx ready|Both stacks ready|Separate persistent volumes|18 healthy, migrations exit 0|Development credentials and HTTP|
|Optional MinIO|storage profile|No dependency|Postgres storage|Private data stored|Startup passed without MinIO|Original tag unavailable|
|Registration, login, BCrypt, refresh and logout|main.tsx, AuthController|Connected|Implemented|core users and sessions|Smoke and browser passed|No rate limiting|
|Authorization and forged identities|AccountGuard, service security|Role-aware|JWT, role and session checks|core sessions|Smoke and management passed|Existing sockets can outlive revocation|
|Password recovery and email verification|Advanced.tsx, AuthController|Forms|Simulated delivery|Hashed single-use challenges|Management passed|No email provider|
|Profile, photo and files|EditProfile, AvatarController, auth/files|Connected|Owner access|Private Postgres data|Photo browser and file API passed|PNG, JPEG and text only|
|Live feed, filters, search, history, feedback|main.tsx, lib/api.ts|Connected|TripController and RequestController|Owner schemas|Browser and API passed|Limited page size|
|Create, join, capacity, cancel and details|TripController, composer|Connected|Conditional join|trip_service|Smoke race 200 and 409|No full route planner|
|Requests, ownership, acceptance and completion|RequestController, Interaction|Connected|Exclusive transition|marketplace_service|Smoke and portfolio passed|Handover self-confirmed|
|GPS, manual city switch, radius and distance|Advanced.tsx, PostGIS queries|Connected|Nearest-first|Approximate points|Four-city API and browser override passed|Physical GPS untested, manual coordinates needed|
|Map and empty discovery|Leaflet, Advanced.tsx|On demand|Uses discovery endpoints|Same locations|Map and attribution visible|External tile availability|
|Private and public communities, search and kinds|CirclesController, Circles|Connected|Approval and membership|core communities and memberships|Public and private flows passed|Legacy rows may lack a location|
|Scoped moderators, announcements and posts|CirclesController|Connected|Scoped checks|Membership and posts|Promotion, denial, hide and leave passed|Removal blocks rejoining|
|Grocery trip item request and private handover|Interaction, TripController, RequestController|Connected|Owner reserves capacity|Separate reservation and request|Browser and concurrent API passed|No cross-service crash recovery|
|Pharmacy, shopping, office and corporate errands|Composer, category filters|Shared workflow|Shared trip and request APIs|Category field|Source review and pharmacy seed|No specialized regulated fulfillment or separate E2E for each category|
|Individual sale, borrowing, group buy and deals|Market, PortfolioController|Connected|Inventory and orders|Listings and orders|All four vendor order types passed|Group buys pool reservations without a threshold. Personal sale path lacks separate E2E|
|Explainable live ranking|For you, matching-service/app/main.py|Connected|Distance, time, locality, reviews, membership and category|Reads owner APIs|Unit and geographic checks passed|Destination uses area, no route geometry|
|Explore Demo and realistic seed|Explore, demo.yml, infrastructure/demo.sql|Three roles|Flag and DB guard|Separate DB and broker|Role login and primary rejection passed|Shared mutable demo personas|
|Admin accounts, roles, suspension|Admin, Management|Connected|Guarded actions|core users and audit|Promotion, demotion, suspension and restore passed|First admin manually provisioned|
|Admin circles, vendors, reports and subscriptions|Admin, Management|Connected|Review actions|core|Approval, rejection, resolution and expiry passed|Archive and reopen untested|
|Trip, listing, order, reward oversight|Admin, PortfolioController, TripController|Connected|Service-local actions|Activity, credit and audit tables|Module reads and listing hide passed|Not all cancellation, restore or credit actions tested|
|Health, stats, audit, search, filters, pagination|Admin, matches/system|Connected|Service summaries|Live counts and audit|Health, module reads and search passed|Page boundaries and every filter untested|
|Vendor application, business profile and area|Vendor, Management|Connected|Approval and radius|core vendor profiles|Management and city checks passed|No separate vendor directory|
|Catalogue, stock, discounts, orders, analytics|Vendor, PortfolioController|Connected|Ownership and pricing|marketplace_service|Stock rejection, order lifecycle and analytics access passed|Second approved vendor isolation needs dedicated test|
|Persistent chat, blocking and unread count|Chat, ParticipantChat, Interaction|Connected|Participant sockets|Messages, seen state, blocks|Reconnect and block APIs passed|Unread count transitions not individually asserted|
|Notifications and events|Inbox, RabbitMQ outbox|Socket and polling|Consumer and retry|Unique events|Live reward and RabbitMQ passed|Socket-only delivery and outage recovery untested|
|Reviews, trust and reporting|Interaction, EditProfile, Management|Connected|Completed help only for reviews|Reviews and reports|Duplicate rejection and report resolution passed|Trust calculation only source reviewed|
|Rewards, levels, badges and board|Hub, PortfolioController|Connected|Once per completion|Ledger and membership|Single credit and board read passed|Level thresholds and ranking ties untested|
|Subscription and Razorpay TEST|PlanController, main.tsx|Demo and optional checkout|Signature and capture logic|Plans and receipts|Activate, cancel, expire and disabled checkout passed|No provider keys or external verification|
|Mobile, tablet, desktop, dark theme and dialogs|main.tsx, advanced.css, responsive.mjs|Implemented|Live workflows|Fresh QA accounts|10 widths passed|Physical devices, full keyboard and contrast audit pending|
|Collection, docs and delivery|docs, QA_REPORT.md, README.md|Gallery|Local scripts|No volume deletion|Archive validated|Postman runner and hosted deployment untested|