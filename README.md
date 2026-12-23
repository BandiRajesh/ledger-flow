# LedgerFlow

A Java 21 / Spring Boot engine for atomic, idempotent, double-entry journal
posting. This first slice records one debit and one equal credit per journal in
a local H2 database. It does not move real money, connect to banks, or provide a
production financial system.

## Run

Requires JDK 21. The checked-in wrapper downloads Maven 3.9.12 on first use;
dependency downloads need internet access.

```sh
./mvnw clean verify
./mvnw spring-boot:run
```

The API binds to `127.0.0.1:8081`. Data persists in `./data/ledger-flow.mv.db`
relative to the launch directory and is ignored by Git. Only one application
instance should use this database. Tests use an isolated in-memory H2 database.
`LEDGER_DB_URL` can select another H2 path. `SERVER_PORT` changes the HTTP port.
`GET /actuator/health` reports process and database health.

## Post and replay a journal

```sh
curl -i -X POST http://localhost:8081/api/v1/journals \
  -H 'Content-Type: application/json' \
  -d '{"idempotencyKey":"invoice-42","debitAccount":"CASH","creditAccount":"REVENUE","amount":125.50,"reference":"Invoice 42"}'
```

The first request returns 201, a journal ID, a Location, and
`Idempotency-Replayed: false`. Repeating the same payload returns the same journal
with 200 and `Idempotency-Replayed: true`. Reusing the key for a different amount,
account pair, or reference returns 409. Numerically equal amounts such as 1.0 and
1.00 compare equally. Keys are case sensitive and are retained indefinitely.

```sh
curl http://localhost:8081/api/v1/journals/ID
curl http://localhost:8081/api/v1/accounts/CASH/balance
curl http://localhost:8081/api/v1/accounts/REVENUE/balance
```

Amounts are positive USD values, maximum 16 integer digits and 2 fractional
digits, using BigDecimal and SQL NUMERIC(18,2). USD is the only currency. Account
codes match `[A-Z0-9_-]{1,40}`, and debit/credit accounts must differ. Idempotency
keys match `[A-Za-z0-9_-]{1,80}`; reference is nonblank and at most 200 characters.
Malformed requests, including bodies with more than one JSON value, return 400.
Unknown journal IDs return 404.

## List journals

`GET /api/v1/journals` returns a page of journals sorted by ascending journal
ID. Use `limit` to request 1–100 records per page, with 50 by default. The response
contains `journals` and `nextCursor`. Pass a non-null `nextCursor` as the `after`
parameter to start after that journal ID.

```sh
curl 'http://localhost:8081/api/v1/journals?limit=25'
```

A null cursor means there were no more journals when the page was read. Each page
uses the current database contents. Journals posted between requests appear on a
later page only if their IDs sort after the cursor. When supplied, `after` must
be a full hyphenated UUID. Blank or malformed cursors and invalid limits return
400.

## Read balances

Balances are **debits minus credits**, not spendable balances. After this example,
CASH is +125.50 and REVENUE is -125.50. Accounts are implicit labels, so an unused
account returns 0.00. Negative balances are allowed; normal account-side rules,
overdraft policy, chart-of-accounts registration, and multi-currency conversion
are not implemented.

## Read an account statement

`GET /api/v1/accounts/{account}/statement` returns posted debit and credit
entries for one account. Each entry contains the journal ID, side, positive
amount, reference, and posting timestamp. The response identifies the account
and currency, which is USD.

```sh
curl 'http://localhost:8081/api/v1/accounts/CASH/statement?limit=25'
```

Entries are sorted by ascending journal ID. The page size defaults to 50 and
accepts 1–100. Pass a non-null `nextCursor` as `after` to continue for the same
account. A null cursor marks the end of the rows visible when the page was read.
New postings appear on later pages only when their journal IDs sort after the
cursor. An unused account returns an empty page. Invalid account codes, limits,
and cursors return 400.

## Consistency and verification

A Spring transaction inserts the journal and both entry rows together. A unique
idempotency key prevents duplicate journal records. The service serializes the
entire transaction, including commit, inside one JVM. This defines the supported
single-instance concurrency model; distributed posting and retries across
multiple nodes are future work.

The append-only HTTP API has no edit/delete endpoint. Each posting balances to
zero across all accounts. Balances are derived from entries, avoiding a second
mutable balance store. Schema constraints enforce positive amounts, distinct
accounts, valid sides, and journal references. Direct database access can bypass
application invariants and is outside this API's trust boundary.

`./mvnw clean verify` checks arithmetic, HTTP validation, duplicate payloads,
concurrent idempotent replay, and rollback when the second entry fails. GitHub
Actions runs this build on pushes, pull requests, manual dispatch, and weekly.
Dependabot proposes Maven and Actions updates without automatic merging.

## Limits and planned work

There is no authentication, authorization, audit signing, database migration
versioning, account-type model, reconciliation, event delivery, or disaster
recovery tooling. H2 uses a local development configuration. Keep it on a trusted
machine, restrict database-file access, and do not use real financial/customer
data. Public deployment requires access controls and further engineering.

See [ROADMAP.md](ROADMAP.md) for distinct accounting milestones,
[AI_USAGE.md](AI_USAGE.md) for AI contribution disclosure, and
[CONTRIBUTING.md](CONTRIBUTING.md) for contribution guidance.
Licensed under [Apache 2.0](LICENSE).
