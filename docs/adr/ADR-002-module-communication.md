# ADR-002 — Module communication

**Status:** Proposed for team review; partially implemented and verified.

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
- Preserve stable event identifiers where supplied by the core contract. Integration-generated identifiers, duplicate publication across paths, REFUNDED mapping and failure-reason preservation need end-to-end verification.
- Consumers must handle repeated delivery safely. Reconciliation event ingestion alone is not proof that a settlement report consumes those events.
- RabbitMQ is optional by configuration. Logging-only behavior is not durable delivery. A transactional outbox, publisher confirms and dead-letter handling are recommended reliability improvements, not claimed as implemented.
- Unit tests passed; the latest broker integration test was skipped. Verify broker routing, consumer behavior and rollback/no-publication with isolated test infrastructure.
