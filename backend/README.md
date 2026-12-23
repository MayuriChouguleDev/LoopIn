# Backend service map

The monorepo reserves one independently buildable module per business boundary: `api-gateway`, `auth-service`, `user-service`, `community-service`, `trip-service`, `marketplace-service`, `order-service`, `payment-service`, `subscription-service`, `gamification-service`, `chat-service`, `notification-service`, `vendor-service` and `admin-service`.

`api-gateway`, `auth-service`, `trip-service` and `marketplace-service` now form the first Java slice. The remaining boundaries are intentionally sequenced behind the persisted marketplace flow; they must not be created as disconnected placeholder APIs. Each service owns its schema and publishes the event envelope documented in [events.md](../docs/events.md).
