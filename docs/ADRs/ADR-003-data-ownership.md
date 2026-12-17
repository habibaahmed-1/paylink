# ADR-003 — Data ownership and financial consistency

**Status:** Accepted and verified against PostgreSQL 16 (Flyway + `hibernate.ddl-auto=validate`).

## Context
FR-3–5, FR-12 and FR-25 require exact monetary arithmetic, ledger-derived balances, no double charging and traceable movements. Support must not directly overwrite balances.

## Alternatives
| Alternative | Benefits | Trade-offs |
|---|---|---|
| Shared mutable balance tables | Fast balance reads | Multiple writers can introduce lost updates and poor traceability |
| Separate database per module | Strong physical ownership | Distributed consistency and higher operational cost |
| Shared relational database with logical ownership and append-only ledger | Local transactions, clear financial history and simpler deployment | Requires access discipline and database-level safeguards |

## Decision
Account/wallet owns customers, wallets, account restrictions and wallet ledger entries. Core payment owns payment and refund state; catalog owns biller and configuration data; integration owns delivery, callback and reconciliation data. Shared audit records financial and staff actions. Access wallet mutations through WalletPort. Compute available and held balances by summing ledger deltas; use BigDecimal and decimal columns. Serialize wallet mutations with a wallet-row lock. Enforce unique operation/reference for ledger writes and unique event kind/wallet/reference/action for money-movement audit records. Keep the audit insert within the financial transaction. Staff actions remain separate records.

## Consequences and verification
- Duplicate identical movements must not create additional ledger or audit records; conflicting amounts must be rejected.
- Append-only repository behavior should be paired with strict PostgreSQL `REVOKE UPDATE, DELETE` roles in production deployments.
- Existing support queries use dedicated service lookups and `JdbcDailyTransactionSummaryProvider` read projections across `payments` and `wallet_ledger` tables.
- Initiator/reason fields on financial and staff audit records are verified end-to-end across top-ups, payments, agent commissions, refunds, and support actions.
- All 21 Flyway SQL migrations run cleanly on PostgreSQL 16 via `spring-boot-starter-flyway`, and concurrent burst load testing (`400/400` parallel payments) confirmed zero negative balances and exact ledger-derived arithmetic.
