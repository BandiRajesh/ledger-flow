CREATE TABLE IF NOT EXISTS journals (
    id VARCHAR(36) PRIMARY KEY,
    idempotency_key VARCHAR(80) NOT NULL UNIQUE,
    debit_account VARCHAR(40) NOT NULL,
    credit_account VARCHAR(40) NOT NULL,
    amount NUMERIC(18,2) NOT NULL CHECK (amount > 0),
    reference VARCHAR(200) NOT NULL,
    created_at VARCHAR(40) NOT NULL,
    CHECK (debit_account <> credit_account)
);
CREATE TABLE IF NOT EXISTS ledger_entries (
    journal_id VARCHAR(36) NOT NULL REFERENCES journals(id),
    account VARCHAR(40) NOT NULL,
    side VARCHAR(6) NOT NULL CHECK (side IN ('DEBIT', 'CREDIT')),
    amount NUMERIC(18,2) NOT NULL CHECK (amount > 0),
    PRIMARY KEY (journal_id, side)
);
CREATE INDEX IF NOT EXISTS idx_entries_account_journal ON ledger_entries(account, journal_id);
