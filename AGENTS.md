# LoopIn engineering notes

- Keep service database ownership explicit; never share JPA entities between services.
- Use integer paise for money and UUIDs for public identifiers.
- Keep approximate locations public and handover details private to authorized participants.
- Domain events use the envelope in `docs/events.md` and are idempotent.
- Simulated integrations must be labelled and must not silently become production providers.
