# LoopIn follow-up plan · 23 December 2026

See [current status](PROJECT_STATUS.md), [evidence](QA_REPORT.md) and [requirement gaps](REQUIREMENTS_MATRIX.md). The local Advanced Edition is running. Prioritize reliability before expanding functionality.

## Day 2

1. **P0 — Protect data.** Back up both databases and restore to disposable instances. Test that demo credentials and service identities cannot cross boundaries. Restrict DB roles, add recovery throttling and close suspended sessions on open sockets.
2. **P0 — Reconcile reservations.** Inject a failure between remote capacity reservation and local acceptance. Add an idempotent repair path and prove no lost slots or duplicate credits after retries.
3. **P1 — Expand QA.** Test two approved vendors, personal sales, individual errand categories, all admin reversals, paging, unread counts and level thresholds. Add browser coverage for keyboard, zoom, contrast, mobile Safari and physical GPS. Exercise hosted CI and the Postman collection on disposable data.
4. **P1 — Improve discovery.** Handle legacy locations, add a vendor directory, test city switching after publishing and evaluate route-aware scoring. Define group order thresholds and cancellation rules before extending pooled reservations.
5. **P2 — Prepare external integrations.** Verify a mail sandbox, Razorpay TEST with authorized test keys, storage scanning and tile capacity. Keep MinIO optional. Add multi-instance chat delivery, observability and outage drills. Reassess [release gates](DEPLOYMENT_READINESS.md) before public exposure.