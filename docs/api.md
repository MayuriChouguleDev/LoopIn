# Local API

Base URL http://127.0.0.1:8080/api/v1. Import [the Postman collection](postman_collection.json). Set email and password as private environment variables. Login and refresh save the access token locally in the collection. Do not share exported tokens. Use separate client sessions for two identities.

Unless marked public, send Authorization Bearer with the returned accessToken. All money is integer paise. Dates use ISO 8601 with timezone. IDs are UUIDs for LoopIn resources.

| Method | Path | Contract |
|---|---|---|
| POST | /auth/register | Public. email, password, optional displayName. 201 or 409 |
| POST | /auth/login | Public. email, password. Returns user and 10-minute JWT plus HttpOnly refresh cookie |
| POST | /auth/refresh | Cookie, rotated on use with a new seven-day expiry |
| POST | /auth/logout | Revokes the current refresh cookie. Existing access JWT stays valid until expiry |
| GET | /auth/me | Current user and roles |
| GET, POST | /auth/avatar | Own photo as data URI. POST multipart image, PNG/JPEG up to 1 MB and 2048px each dimension, stored as 160px PNG |
| GET, POST | /auth/circles | Public circles for signed-in users. Create with name |
| POST | /auth/circles/{id}/join or /leave | Change membership |
| GET | /auth/plan | Local entitlement and test checkout availability |
| POST | /auth/plan/demo or /cancel | Activate for 30 days or cancel |
| POST | /auth/plan/order or /verify | Optional Razorpay TEST only. Verification accepts razorpay_order_id, razorpay_payment_id and razorpay_signature |
| GET, POST | /trips | List and create. Required title, category, departureAt in the future and capacity 1–100 |
| GET, POST | /requests | List and create. Required title, category and budgetPaise. Optional future deadlineAt |
| GET | /trips/{id} or /requests/{id} | Public activity fields and caller-specific mine and joined flags |
| POST | /trips/{id}/join or /cancel | Unique membership within capacity, owner cancellation |
| POST | /requests/{id}/accept or /complete | Exclusive non-owner acceptance and requester confirmation |
| GET | /requests/inbox | Caller notifications and points ledger |
| GET | /requests/listings | Active local listings |
| POST | /requests/vendor/listings | VENDOR or ADMIN, title and pricePaise |
| GET | /requests/admin/stats | ADMIN request totals |
| POST | /requests/admin/listings/{id}/hide | ADMIN moderation |
| GET | /matches | Live candidates. Required lat and lon, optional category and km |
| POST | /matches | Score supplied candidates using the five-factor contract |
| GET | /matches/health | Matching readiness through authenticated gateway |

Trip and request bodies also accept public detail, area and paired lat and lon rounded to two decimal places. Listings accept q, category, history=true for personal history and paired lat and lon with km from 1 to 100. Each service returns at most 100 items. The UI uses approximate neighbourhood centres. Invalid input normally returns 400, malformed matching bodies 422, missing authentication 401, forbidden operations 403, missing activities 404 and conflicting actions 409.

WebSocket /api/v1/requests/chat/{id} uses the same frontend origin. The browser supplies protocols loopin and its short-lived access JWT. Gateway converts the credential to a bearer header before forwarding. The marketplace checks the two participants and ACCEPTED status. Messages persist in PostgreSQL. Live fan-out is scoped to one instance.

## Trusted local role bootstrap

Use trusted local SQL administration for a known account. Replace the example email with the intended account. Log in again after the change. ADMIN also has vendor listing permission. Do not grant these roles through public registration.

```sql
UPDATE core.users SET roles=ARRAY['USER','VENDOR'] WHERE email='vendor@example.invalid';
UPDATE core.users SET roles=ARRAY['USER','ADMIN'] WHERE email='admin@example.invalid';
```
## Advanced API

Import [the collection](postman_collection.json). Use base http://127.0.0.1:8080/api/v1 for primary traffic. Set base to http://127.0.0.1:5174/api/v1 for all demo operations, choose one sandbox login and keep each role in a separate environment. Supply IDs from successful responses and clear stale token overrides when changing roles. Avoid running all actions in sequence. Several actions conflict by design. Refresh and logout use cookies. Omit stale bearer credentials on refresh.

- Discovery supports lat, lon and km on trips, requests, matches, auth/circles and requests/listings. Matching exposes GET matches/system to administrators.
- auth/business submits an application. auth/circles owns posts, roster and membership actions. auth/files accepts multipart field file with a plain text attachment up to 1 MB in primary mode.
- requests with a tripId targets a trip owner. requests/{id}/messages returns participant history. requests/chat/alerts is the inbox socket. requests/{id}/review requires completed help.
- requests/sell and requests/vendor/listings publish inventory. Reserve at requests/listings/{id}/order. The order ID identifies ready, collect, return and cancel transitions.
- auth/admin, trips/admin and requests/admin route to the owning service. Provide the UUID of the record shown in the relevant module when invoking actions. See [operator guide](MANAGEMENT.md).
