# ADR-002 — Module communication

**Status:** Accepted and verified against live RabbitMQ (`RabbitMqIntegrationTest`).

## Context
Payment initiation requires immediate account checks and wallet decisions. Notification delivery and reconciliation ingestion should not be part of the synchronous financial decision. Payment events must not be published for rolled-back transactions.

## Alternatives
| Alternative | Benefits | Trade-offs |
|---|---|---|
| Direct synchronous calls everywhere | Simple immediate feedback | Notification and integration failures can propagate into payment processing |
| Broker-only communication | Decoupling and independent consumers | Eventual consistency complicates immediate balance checks and authorization |
| Synchronous ports plus asynchronous outcome events | Immediate financial decisions and decoupled follow-up | Requires explicit event contracts, deduplication and operational monitoring |

## Decision
Use WalletPort and AccountAccessPort for synchronous financial and account checks. Use the shared PaymentEvent contract for core outcomes and PaymentOutcomeNotification for integration outcomes. Adapt both into RabbitPaymentEvent for broker delivery. The core dispatcher publishes after commit; the integration bridge listens after commit. The RabbitMQ topic exchange routes payment outcomes to notification and reconciliation queues. LocalEventBus implements in-process publish/subscribe (Observer); external billers are isolated behind Adapter contracts.

## Consequences and verification
- Preserve stable event identifiers where supplied by the core contract and map failure/refusal reasons cleanly across bridges.
- Consumers must handle repeated delivery safely (`TopUpCallbackStorageTest` verifies duplicate/concurrent callback idempotency).
- RabbitMQ is enabled cleanly in Docker Compose (`PAYLINK_EVENTBUS_RABBIT_ENABLED=true`, `PAYLINK_NOTIFICATIONS_ENABLED=true`); in test profiles `LocalEventBus` provides deterministic synchronous dispatch. A transactional outbox remains a documented production hardening step for at-least-once broker guarantees.
- Both unit tests and `RabbitMqIntegrationTest` (`1/1` live broker round-trip) pass against the Dockerized RabbitMQ 4 container.
