-- 1. Categories for transfers and for lending/borrowing.
ALTER TABLE categories DROP CONSTRAINT categories_type_check;
ALTER TABLE categories ADD CONSTRAINT categories_type_check CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER', 'DEBT'));

-- 2. Lending and borrowing. A debt is the record of who and how much; money moves only through transactions of
--    type LEND (money leaves an account: lending, or paying back what you borrowed) and BORROW (money arrives:
--    borrowing, or being paid back), each pointing at its debt.
CREATE TABLE debts (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    person       VARCHAR(100)  NOT NULL,
    direction    VARCHAR(10)   NOT NULL CHECK (direction IN ('LENT', 'BORROWED')),
    amount       NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency     CHAR(3)       NOT NULL,
    category_id  UUID REFERENCES categories (id) ON DELETE SET NULL,
    occurred_at  TIMESTAMPTZ   NOT NULL,
    due_date     DATE,
    note         VARCHAR(500),
    settled_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ,
    version      BIGINT        NOT NULL DEFAULT 1,
    sync_xid     xid8          NOT NULL DEFAULT pg_current_xact_id(),
    sync_seq     BIGINT        NOT NULL DEFAULT nextval('sync_change_seq')
);
CREATE INDEX ix_debts_user ON debts (user_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_debts_sync ON debts (user_id, sync_xid, sync_seq);

ALTER TABLE transactions ADD COLUMN debt_id UUID REFERENCES debts (id);
CREATE INDEX ix_transactions_debt ON transactions (debt_id) WHERE debt_id IS NOT NULL;
ALTER TABLE transactions DROP CONSTRAINT transactions_type_check;
ALTER TABLE transactions ADD CONSTRAINT transactions_type_check
    CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER', 'LEND', 'BORROW'));
ALTER TABLE transactions DROP CONSTRAINT ck_transactions_accounts;
ALTER TABLE transactions ADD CONSTRAINT ck_transactions_accounts CHECK (
    (type = 'INCOME'   AND source_account_id IS NULL     AND destination_account_id IS NOT NULL) OR
    (type = 'EXPENSE'  AND source_account_id IS NOT NULL AND destination_account_id IS NULL) OR
    (type = 'TRANSFER' AND source_account_id IS NOT NULL AND destination_account_id IS NOT NULL
                       AND source_account_id <> destination_account_id) OR
    (type = 'LEND'     AND source_account_id IS NOT NULL AND destination_account_id IS NULL AND debt_id IS NOT NULL) OR
    (type = 'BORROW'   AND source_account_id IS NULL     AND destination_account_id IS NOT NULL AND debt_id IS NOT NULL));

-- A transaction moving to another debt counts as a change for sync.
DROP TRIGGER tr_transactions_sync_change ON transactions;
DROP TRIGGER tr_transactions_sync_same ON transactions;
CREATE TRIGGER tr_transactions_sync_change BEFORE UPDATE ON transactions FOR EACH ROW
    WHEN (ROW(NEW.type, NEW.amount, NEW.currency, NEW.source_account_id, NEW.destination_account_id, NEW.category_id,
              NEW.occurred_at, NEW.payee, NEW.note, NEW.deleted_at, NEW.debt_id)
          IS DISTINCT FROM
          ROW(OLD.type, OLD.amount, OLD.currency, OLD.source_account_id, OLD.destination_account_id, OLD.category_id,
              OLD.occurred_at, OLD.payee, OLD.note, OLD.deleted_at, OLD.debt_id))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_transactions_sync_same BEFORE UPDATE ON transactions FOR EACH ROW
    WHEN (ROW(NEW.type, NEW.amount, NEW.currency, NEW.source_account_id, NEW.destination_account_id, NEW.category_id,
              NEW.occurred_at, NEW.payee, NEW.note, NEW.deleted_at, NEW.debt_id)
          IS NOT DISTINCT FROM
          ROW(OLD.type, OLD.amount, OLD.currency, OLD.source_account_id, OLD.destination_account_id, OLD.category_id,
              OLD.occurred_at, OLD.payee, OLD.note, OLD.deleted_at, OLD.debt_id))
    EXECUTE FUNCTION sync_keep();

CREATE TRIGGER tr_debts_sync_insert BEFORE INSERT ON debts FOR EACH ROW EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_debts_sync_change BEFORE UPDATE ON debts FOR EACH ROW
    WHEN (ROW(NEW.person, NEW.direction, NEW.amount, NEW.currency, NEW.category_id, NEW.occurred_at, NEW.due_date,
              NEW.note, NEW.settled_at, NEW.deleted_at)
          IS DISTINCT FROM
          ROW(OLD.person, OLD.direction, OLD.amount, OLD.currency, OLD.category_id, OLD.occurred_at, OLD.due_date,
              OLD.note, OLD.settled_at, OLD.deleted_at))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_debts_sync_same BEFORE UPDATE ON debts FOR EACH ROW
    WHEN (ROW(NEW.person, NEW.direction, NEW.amount, NEW.currency, NEW.category_id, NEW.occurred_at, NEW.due_date,
              NEW.note, NEW.settled_at, NEW.deleted_at)
          IS NOT DISTINCT FROM
          ROW(OLD.person, OLD.direction, OLD.amount, OLD.currency, OLD.category_id, OLD.occurred_at, OLD.due_date,
              OLD.note, OLD.settled_at, OLD.deleted_at))
    EXECUTE FUNCTION sync_keep();

-- 3. Per-user category settings: pinned for quick access (in pin_order), or hidden. Works for system categories too.
CREATE TABLE category_prefs (
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id  UUID        NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    pinned       BOOLEAN     NOT NULL DEFAULT FALSE,
    pin_order    INT         NOT NULL DEFAULT 0,
    hidden       BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    version      BIGINT      NOT NULL DEFAULT 1,
    sync_xid     xid8        NOT NULL DEFAULT pg_current_xact_id(),
    sync_seq     BIGINT      NOT NULL DEFAULT nextval('sync_change_seq'),
    PRIMARY KEY (user_id, category_id)
);
CREATE INDEX ix_category_prefs_sync ON category_prefs (user_id, sync_xid, sync_seq);
CREATE TRIGGER tr_category_prefs_sync_insert BEFORE INSERT ON category_prefs FOR EACH ROW EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_category_prefs_sync_change BEFORE UPDATE ON category_prefs FOR EACH ROW
    WHEN (ROW(NEW.pinned, NEW.pin_order, NEW.hidden) IS DISTINCT FROM ROW(OLD.pinned, OLD.pin_order, OLD.hidden))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_category_prefs_sync_same BEFORE UPDATE ON category_prefs FOR EACH ROW
    WHEN (ROW(NEW.pinned, NEW.pin_order, NEW.hidden) IS NOT DISTINCT FROM ROW(OLD.pinned, OLD.pin_order, OLD.hidden))
    EXECUTE FUNCTION sync_keep();
