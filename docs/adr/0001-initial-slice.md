# ADR 0001: Start with a vertical slice

We begin with a feed, trip/request composer and matching service before implementing every service. This provides a demonstrable user loop and prevents disconnected scaffolding. External integrations remain explicit adapters and all future service boundaries are documented before persistence is shared.
