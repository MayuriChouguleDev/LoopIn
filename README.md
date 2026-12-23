# LoopIn

**Going somewhere? Take someone else's to-do with you.**

LoopIn is a location-based marketplace for trips and neighbour requests. The portfolio demo uses live services and persistent records. There is no automatic fallback to sample data.

## Start on Windows

Install Docker Desktop with Linux containers and Compose v2, and Python 3.11+ for the launcher. Open PowerShell at the project root.

```powershell
cd D:\certificates\LoopIn
.\start-loopin.bat
```

The first build downloads images and dependencies. The launcher creates missing local credentials, preserves existing .env and .jwt.secret, builds the images, runs additive SQL scripts and waits for readiness. Keep the original PostgreSQL password when reusing an existing volume. Local hosts need no Maven, Node or pip packages for the container path. On Linux use `python3 start.py`.

- Open [LoopIn](http://127.0.0.1:5173) and create an account with a password of at least 12 characters and at most 72 UTF-8 bytes.
- [Gateway health](http://127.0.0.1:8080/actuator/health) and [RabbitMQ management](http://127.0.0.1:15672) are local development endpoints.
- The default host ports include PostgreSQL 55432, Redis 6379 and RabbitMQ 5672. Windows PostgreSQL can continue using 5432.
- Run `docker compose --profile app ps -a` for status. The migrate job should exit with code 0. Run `docker compose --profile app logs --tail 80 marketplace-service` to inspect a service.
- Use `.\start-loopin.bat stop` to stop without deleting data. Use `.\start-loopin.bat --no-build` to restart existing images. Avoid deleting volumes.
- The storage profile is optional. The original MinIO image lookup failed. Local avatars use PostgreSQL, so this application requires no object store.

## Explore Demo

Use the three buttons on the login screen or open [User](http://127.0.0.1:5174/?demo=user), [Vendor](http://127.0.0.1:5174/?demo=vendor) or [Admin](http://127.0.0.1:5174/?demo=admin) in separate browser profiles. The 5174 sandbox uses shared, persistent example accounts. Never enter personal information there. Use a recent Compose v2 with YAML override support.

Expand location, allow GPS on localhost or enter a locality and coordinates. Select the search radius. Baner, Kolhapur, Mumbai and Bengaluru are shortcuts. For you offers a map. Only share approximate areas publicly. See [management](docs/MANAGEMENT.md), [coverage](REQUIREMENTS_MATRIX.md), [QA](QA_REPORT.md) and [deployment](DEPLOYMENT_READINESS.md).

## Two-person demonstration

1. In one browser window register an account. Create a trip with a future departure and a request in Baner.
2. Open the same URL in an InPrivate window. Register a different user. Explore **For you**, choose Baner, then join the trip and accept the request.
3. Both users open **History** and **Private live chat** on the accepted request. Messages persist. Reopen the chat to check history. Keep precise handover instructions out of public posts.
4. The requester confirms receipt. The helper earns 10 nonmonetary points once. Check notifications after the next inbox refresh.
5. Try public community circles, theme switching and profile photo upload. The optional free demo plan unlocks the recommendation radius selector in the UI for 30 days. Cancelling immediately restores the default. No billing or automatic renewal.
6. Registration grants USER only. Apply in Vendor for administrator approval. Bootstrap the first administrator through trusted local SQL. See [API notes](docs/api.md).

## Verify locally

For host tests use Python 3.14, Node 22 or 24, local Edge, Maven and JDK 21 or compatible. Keep the Docker application running for the live suites.

```powershell
foreach ($module in Get-ChildItem backend/*/pom.xml) { mvn.cmd -B -f $module.FullName verify }
cd frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
node browser.mjs
cd ../matching-service
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m pytest -q
cd ..
matching-service\.venv\Scripts\python.exe smoke.py
matching-service\.venv\Scripts\python.exe portfolio.py
matching-service\.venv\Scripts\python.exe roles.py
matching-service/.venv/Scripts/python.exe advanced_checks.py
matching-service/.venv/Scripts/python.exe management_checks.py
node frontend/account.mjs
node frontend/advanced.mjs
node frontend/responsive.mjs
```

These suites create unique QA records. The roles suite uses Docker to temporarily grant its own newly registered accounts elevated roles and then reverts them. Run on a local development database only.

## Optional test checkout

The default is disabled. Only on a local test setup, place a matching pair of Razorpay test credentials in the ignored .env using RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET. Set RAZORPAY_ENABLED=true and restart. The server requires an rzp_test_ key, creates a fixed INR 99 test order, verifies the signature, checks the provider's captured payment and prevents duplicate redemption. The external path has not been tested with provider credentials. The free local plan works independently. Never supply live keys.

See [project status](PROJECT_STATUS.md), [architecture](docs/architecture.md), [API](docs/api.md), [events](docs/events.md) and [remaining work](IMPLEMENTATION_PLAN.md).