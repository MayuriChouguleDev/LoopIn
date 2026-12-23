# Local QA · 23 December 2026

Windows, Docker Desktop and headless Microsoft Edge. The browser used the Nginx frontend and local gateway. Test data persists. Role-grant scripts targeted fresh QA accounts and restored temporary grants. The shared demo has its own persistent dataset.

## Automated results

|Suite|Observed result|
|---|---|
|Java builds|Four modules packaged. Three auth tests passed. Other Java behavior was exercised through live APIs.|
|Matching pytest|2 passed. Starlette warned about its httpx test client and pytest could not update its local cache.|
|Frontend|3 Vitest tests passed. TypeScript, Vite and Docker image builds passed.|
|Compose|18 healthy services, both migration jobs exited 0. Primary and demo frontends started and served browser traffic.|
|smoke.py|Passed registration, login, refresh, profile, identity checks, search, creation, location and history. Competing helpers and last-seat attempts each returned one 200 and one 409.|
|portfolio.py and roles.py|Passed public membership, role denial, completion, one reward, RabbitMQ notifications, vendor publication and admin moderation.|
|advanced_checks.py|Passed primary rejection of demo login and demo token, role denials, scoped moderation, private feed, race for one trip slot, duplicate completion and review rejection, block and unblock, all four order types, stock ownership and admin reads.|
|management_checks.py|Passed account editing, single-use simulated verification, private file access and rejection, approval and rejection, role changes, reports, audit query, disabled checkout, expiration, simulated recovery, token invalidation and suspension.|
|frontend/browser.mjs|Passed two-person registration, refresh persistence, request publication, search, acceptance, conversation, confirmation, photo upload, local plan and logout.|
|frontend/advanced.mjs|Passed three demo visitors, location switch, map marker, moderator promotion and announcement, grocery lifecycle, persisted conversation, review, reward, vendor fulfillment and admin listing search and hide.|
|frontend/account.mjs|Passed 375px private text upload, download and removal, simulated verification, password reset and sign-in with the replacement password after the final rebuild.|
|frontend/responsive.mjs|Ten widths passed. The final issues.json for this suite was empty. The suite ran before the last empty-202 handling and confirmation-copy change. The account suite tested that change separately.|

For Baner in Pune (18.56, 73.79), Kolhapur (16.70, 74.24), Mumbai (19.08, 72.88) and Bengaluru (12.97, 77.59), the 5 km demo queries returned nonempty results restricted to the selected area for trips, requests, circles and matches. The first three collections were ordered by distance. The browser used an emulated Mumbai geolocation, manual Kolhapur entry and a Bengaluru shortcut. A Baner listing appeared locally and was excluded in Mumbai.

## Per-viewport results

[Interactive gallery](responsive-report/index.html) · [ZIP with 223 viewport images and 8 advanced screenshots](LoopIn-responsive-report.zip)

|CSS pixels|Navigation|Layout checks|Live workflow|Sample|
|---|---|---|---|---|
|320 × 640|Bottom|Pass|Pass|[profile](responsive-report/320-profile.png)|
|375 × 812|Bottom|Pass|Pass|[admin](responsive-report/375-admin.png)|
|390 × 844|Bottom|Pass|Pass|[circles](responsive-report/390-circles.png)|
|430 × 932|Bottom|Pass|Pass|[market](responsive-report/430-market.png)|
|768 × 1024|Collapsible|Pass|Pass|[vendor](responsive-report/768-vendor.png)|
|936 × 720|Collapsible|Pass|Pass|[home](responsive-report/936-home.png)|
|1024 × 768|Collapsible|Pass|Pass|[expanded](responsive-report/1024-expanded.png)|
|1280 × 800|Full sidebar|Pass|Pass|[history](responsive-report/1280-history.png)|
|1440 × 900|Full sidebar|Pass|Pass|[home](responsive-report/1440-home.png)|
|1920 × 1080|Full sidebar|Pass|Pass|[admin](responsive-report/1920-admin.png)|

Each width exercised sign-in, trip and request forms, recommendation visibility, category filtering, search, joining, acceptance, chat delivery, completion, cancellation, theme, local plan, module navigation, health and logout. Layout assertions measured horizontal bounds, selected sibling intersections, text bounds, clipping and 44px controls. Reduced motion was requested at 320px.

## Manual screenshot review and corrections

Reviewed sampled images from every width, including the linked screens above, the small request submit area, dark profile, tablet navigation, [map](advanced-report/map.png), [moderator](advanced-report/moderator.png), [vendor](advanced-report/vendor.png) and [chat](advanced-report/chat.png). The narrow profile heading stayed horizontal and the long email wrapped. The short dialog exposed its submit control by scrolling. The map displayed street tiles, a marker and attribution. The sampled cards and sidebars showed no obvious overlap. This was screenshot inspection, not physical-device testing.

Fixed the scaled checkbox, restored the full 100-message display limit and corrected bodyless verification responses. Scoped chat checks to the selected request and gave repeated test runs distinct titles after older QA data produced multiple matches. Refreshed expiring sandbox trips and reran the affected tests. An API run interrupted during restart passed after readiness.

## Coverage limits

The tests cover representative paths. They do not establish that every button, state, browser or input combination works. External email, Razorpay provider calls, physical GPS, full keyboard and screen reader use, automated contrast measurement, queue failure, database disaster recovery, hosted CI and Postman execution remain unverified. See [traceability](REQUIREMENTS_MATRIX.md).