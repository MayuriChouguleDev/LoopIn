# Event envelope

All RabbitMQ events use:

```json
{
  "eventId": "uuid",
  "eventType": "trip.created",
  "schemaVersion": 1,
  "occurredAt": "2026-12-22T00:00:00Z",
  "correlationId": "uuid",
  "producer": "trip-service",
  "payload": {}
}
```

Consumers acknowledge only after an idempotency record is committed. Bounded retries route to a dead-letter queue.
