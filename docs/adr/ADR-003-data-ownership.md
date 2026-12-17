# ADR-003 — Data ownership and financial consistency

**Status:** Proposed for team review; current implementation has remaining verification gaps.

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
- Append-only repository behavior does not prove database-level protection against arbitrary updates/deletes. Verify database privileges or enforcement separately.
- Existing support queries currently depend on payment-side services/repositories; an explicit read port is preferable to direct cross-module repository coupling.
- The audit currently retains the first actor/reason for a duplicate movement. Verify that actual initiator identity and specific business reason are available where FR-25 requires them.
- H2 tests passed; PostgreSQL migration compatibility, concurrent operations, rollback and duplicate-data migration readiness remain to be verified. Do not delete existing financial records to force a migration through.
