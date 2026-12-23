# Runtime architecture

React is served by Nginx on 5173. Nginx proxies API and WebSocket traffic to Spring Cloud Gateway on 8080. Development Vite has equivalent routes. Gateway strips X-User-Id, propagates correlation IDs and checks signed identities. Each downstream service validates JWTs independently.

| Service | Internal port | Ownership |
|---|---|---|
| auth-service | 8081 | core users, sessions, circles, profiles, demo entitlement and test order receipts |
| trip-service | 8083 | trip_service trips, participants and item reservations |
| marketplace-service | 8084 | marketplace_service requests, event history, vendor listings, credits, outbox, notifications orders, reviews, blocks and persistent chat |
| matching | 8090 | Stateless FastAPI scorer. Reads available activities from authorized Java HTTP APIs |

PostgreSQL/PostGIS is one development instance with schema boundaries and shared local database credentials. There are no cross-service entity imports. SQL scripts run in filename order on each Compose migration job. Keep changes additive and repeatable.

Marketplace acceptance and completion enqueue service-local outbox records in the business transaction. RabbitMQ confirms publication. A consumer persists notifications with unique event IDs and bounded retries to a dead-letter queue. WebSocket alerts trigger inbox updates with a 12-second polling fallback. Redis is provisioned for future caching.

Live rankings use approximate distance, available timing, locality compatibility, real reviews and community overlap for eligible categories. The supplied-candidate endpoint supports additional destination, reliability and community factors. The live path never fabricates these inputs.
## Advanced services

The primary project serves 5173. The loopin-demo project reuses the same images on 5174 with separate networks, volumes, broker, session cookie name and signing secret. Demo issuance requires both a server flag and the sandbox database name. A database guard limits demo.sql to loopin_demo. Cookies are scoped by host, so separate browser profiles are recommended. The launcher keeps existing volumes.

Gateway AccountGuard consults auth for active sessions and current roles. Auth owns recovery codes, private uploads, vendor approval, circular membership permissions, posts and reports. Moderator authority depends on active membership for the requested circle. Admin views query each responsible service separately. Privileged writes are logged locally.

GPS is rounded to two decimals. PostGIS filters by radius and returns distances. Matching requests eligible activities, trust and affinity over authenticated HTTP. The map uses Leaflet and attributed OpenStreetMap tiles on demand. Manual locations require coordinates. Free text may still disclose sensitive information.

Marketplace validates targeted acceptance with the trip owner and reserves capacity through an authenticated internal call. A conditional update protects capacity and a request ID identifies retries. Trip reservation and marketplace acceptance commit separately. Crashes between them need reconciliation. Listing orders reserve stock and retain a price snapshot in integer paise. Request completion credits the helper once per request. WebSockets load stored participant messages and publish inbox changes.
