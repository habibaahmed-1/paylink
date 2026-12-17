# ADR-001 — Architecture style

**Status:** Proposed for team review; reflects the current backend structure.

## Context
PayLink must preserve financial consistency while supporting multiple billers, account management, asynchronous outcomes and a small development team. FR-3–5 and FR-9–12 require consistent ledger-derived balances and payment processing. The quality targets include 100 payment requests/s for 60 seconds, biller failure isolation, and localized changes when adding billers.

## Alternatives
| Alternative | Benefits | Trade-offs |
|---|---|---|
| Unstructured layered monolith | Simple deployment and local transactions | Cross-feature coupling and unclear ownership grow over time |
| Modular monolith | Local ACID transactions, one deployment, explicit feature boundaries | Requires boundary discipline; one application failure can affect multiple modules |
| Microservices | Independent deployment and scaling | Distributed transactions, network failures, operational complexity and eventual consistency |

## Decision
Use a Spring Boot modular monolith with accountwallet, corepayment, billercatalog, integration and shared contracts. Use PostgreSQL as the intended relational store and RabbitMQ for asynchronous outcome delivery. External billers remain separate adapters. Keep money movement and audit persistence in the same transaction where applicable.

## Consequences and verification
- Local transactions simplify ledger correctness; they do not establish exactly-once broker delivery.
- Modules can evolve independently at source level, but are deployed together.
- The verified test suite passes (`346` unit/slice tests + `13/13` live PostgreSQL/RabbitMQ/adapter integration tests; `87.30%` combined / `78.32%` unit-only domain line coverage). Live Docker burst testing reached `65.0 req/s` (`400/400` concurrent requests) cleanly on a single developer host.
- Review extraction of services only if measured scaling or deployment needs justify the cost.
