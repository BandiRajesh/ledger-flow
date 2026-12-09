# LedgerFlow roadmap

Checked items are shipped. This project focuses on journal correctness and
reliable accounting workflows; ServicePulse focuses on observability.

- [x] Atomic single-currency journal, paired entries, derived balances, input validation.
- [x] Idempotent replay/conflict semantics, single-instance concurrent posting,
  rollback and HTTP tests, persistent local H2 database, Java 21 Maven CI.
- [x] Journal pagination: deterministic ID order, stable cursor, bounded page
  size, and no skipped or duplicated records in tests.
- [ ] Account statements: paginated debit and credit entries for an account.
- [ ] Registered chart of accounts: account type, normal side, closed-account
  policy, and explicit accounting-period rules.
- [ ] PostgreSQL and versioned Flyway migrations: Testcontainers tests for
  restart persistence, cross-connection idempotency races, and transaction rollback.
- [ ] Reversals: new linked balanced journals, never mutation of posted entries;
  prove repeated reversal requests cannot reverse a journal twice.
- [ ] Transactional outbox and event delivery: replay-safe consumers, failures
  before/after publish, and reconciliation against journal totals before Kafka.
- [ ] Reconciliation reports, signed audit export, access controls, backup/restore
  drills, and measured load tests before broader deployment.
- [ ] Multi-currency journals only after explicit currency precision and exchange
  rate accounting rules are designed and tested.

Tests, documented invariants, and honest limits are acceptance criteria for every
milestone. No commit quota or implied financial certification applies.
