# LoopIn project status

Verified locally on Windows 11 with Docker Desktop, 23 December 2026.

## Running Advanced Edition

Open http://127.0.0.1:5173 and register two different accounts in separate browser profiles. Run `.\start-loopin.bat` from this directory to build and start the application. See README.md for the full walkthrough and test commands.

The exact launcher completed successfully. Docker reported nine healthy services per stack including Nginx/React, Spring Cloud Gateway, auth, trip, marketplace, FastAPI matching, PostgreSQL/PostGIS, Redis and RabbitMQ. The one-shot migration job exited successfully. The PostgreSQL container retained the original loopin_postgres-data volume and now uses host port 55432 to avoid the existing Windows PostgreSQL listener. No volumes were deleted. QA accounts and activities were created during tests.

## Verification results

| Check | Observed result |
|---|---|
| Java | All four Maven modules packaged locally and in Docker. Three auth tests passed for signed JWT validation, credential bounds and checkout restrictions |
| Python | Virtual environment repaired with Python 3.14. Two FastAPI tests passed for auth, health, filtering, ranking, custom distances, invalid input and empty results |
| Frontend | Lockfile retained, TypeScript and Vite production build passed. Three Vitest checks passed for paise conversion, error propagation and empty 202 responses |
| smoke.py | Three accounts. Registration, duplicate rejection, login, invalid login, refresh, profile, identity isolation, listing, search, detail, PostGIS, live ranking, history, cancellation and logout passed |
| Concurrent writes | Two competing helpers returned 200 and 409 for one request. One remaining trip spot also returned 200 and 409. Database check found zero duplicate request acceptance events |
| Downstream auth | Direct anonymous calls to both trip and marketplace returned 401 including a forged identity header on the trip call |
| portfolio.py | Circle join/leave, permission denials, completion, single credit and RabbitMQ notification delivery passed |
| roles.py | Vendor publication, denied vendor admin access, admin statistics and hiding a listing passed. QA roles restored |
| Edge Playwright | Desktop and mobile contexts passed registration, publishing, refresh persistence, search, acceptance, history, two-person live WebSocket exchange, confirmation, avatar upload, free plan activation/cancellation and logout |
| Containers | All six application images built. API and browser checks passed against the Compose stack through the gateway and Nginx |

## Advanced Edition

The primary site runs at http://127.0.0.1:5173 and the isolated demo at http://127.0.0.1:5174. All 18 long-running containers reported healthy and both migration jobs exited 0. Earlier QA records remain in the local databases.

Multi-city discovery, community moderation, targeted grocery pickups, persistent chat, trust and reward features, catalogue reservations, vendor approval, management dashboards and local account recovery are connected. The advanced API, management, three-role browser, mobile account and ten-width responsive suites passed their documented scenarios.

Use the [requirements matrix](REQUIREMENTS_MATRIX.md) for individual gaps, the [QA report](QA_REPORT.md) for evidence and [deployment assessment](DEPLOYMENT_READINESS.md) for release gates. Email is simulated and external test checkout is disabled. This build is intended for local evaluation. No real payments, hosted deployment or volume deletion occurred.
