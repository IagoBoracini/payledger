ALTER TABLE accounts
    ALTER COLUMN user_id DROP NOT NULL,
    ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'USER',
    ADD CONSTRAINT accounts_type_check CHECK (type IN ('USER', 'SYSTEM')),
    ADD CONSTRAINT accounts_owner_check CHECK (
        (type = 'USER' AND user_id IS NOT NULL)
        OR (type = 'SYSTEM' AND user_id IS NULL)
    ),
    ADD CONSTRAINT accounts_balance_check CHECK (
        type = 'SYSTEM' OR balance_cents >= 0
    );

CREATE TABLE transactions (
    id UUID PRIMARY KEY,
    type VARCHAR(20) NOT NULL CHECK (type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL')),
    created_by UUID REFERENCES users (id),
    idempotency_key VARCHAR(100),
    description VARCHAR(140),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT transactions_idempotency_unique UNIQUE (created_by, idempotency_key)
);

CREATE TABLE ledger_entries (
    id UUID PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES transactions (id),
    account_id UUID NOT NULL REFERENCES accounts (id),
    direction VARCHAR(6) NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ledger_entries_account ON ledger_entries (account_id, created_at DESC);
CREATE INDEX idx_ledger_entries_transaction ON ledger_entries (transaction_id);
