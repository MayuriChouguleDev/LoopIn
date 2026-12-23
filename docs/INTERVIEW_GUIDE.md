# Demonstrating LoopIn

Start with the two-account scenario in the README. Explain what each service owns using [architecture.md](architecture.md). Show the live checks in smoke.py and portfolio.py.

## How does the app handle competing helpers?

The marketplace updates an OPEN exclusive request conditionally. One transaction wins. A second observes zero changed rows and returns 409. Business history and the notification outbox are in the same transaction. Trip capacity uses a conditional increment and a unique membership. Duplicate membership rolls back the increment.

## How is identity established?

Registration stores BCrypt hashes. The gateway and each service validate signed access tokens. Caller-provided user IDs are ignored. Short-lived access credentials stay in browser memory and rotating refresh credentials use an HttpOnly cookie. Logout revokes refresh capability. The local demonstration still needs production transport and credential hardening.

## Where do recommendations come from?

For you calls FastAPI through the gateway. It obtains eligible activities from the owners' PostGIS searches. Ranked results report distance and time when provided. The separate candidate-scoring API uses location 30%, timing 25%, destination 20%, trust 15% and community 10%. There is no trained model.

## What is simulated?

The demo entitlement and optional Razorpay TEST flow have no real billing. Credits have no cash value. The feed, joins, acceptance, chat and notifications use live local infrastructure. See PROJECT_STATUS.md for coverage and limitations.