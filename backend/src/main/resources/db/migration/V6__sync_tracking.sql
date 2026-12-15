-- Change tracking for the Android app's sync.
--   version:  goes up by one on every real change; the app sends the version it last saw to detect conflicts.
--   sync_xid: the database transaction that made the change; sync_seq orders changes within it.
-- Pull returns rows changed after a cursor (sync_xid, sync_seq), and only from transactions that have committed,
-- so a slow writer can never be skipped. Deleted categories leave a row in category_tombstones.

CREATE SEQUENCE sync_change_seq;

ALTER TABLE accounts     ADD COLUMN version BIGINT NOT NULL DEFAULT 1,
                         ADD COLUMN sync_xid xid8 NOT NULL DEFAULT pg_current_xact_id(),
                         ADD COLUMN sync_seq BIGINT NOT NULL DEFAULT nextval('sync_change_seq');
ALTER TABLE categories   ADD COLUMN version BIGINT NOT NULL DEFAULT 1,
                         ADD COLUMN sync_xid xid8 NOT NULL DEFAULT pg_current_xact_id(),
                         ADD COLUMN sync_seq BIGINT NOT NULL DEFAULT nextval('sync_change_seq');
ALTER TABLE transactions ADD COLUMN version BIGINT NOT NULL DEFAULT 1,
                         ADD COLUMN sync_xid xid8 NOT NULL DEFAULT pg_current_xact_id(),
                         ADD COLUMN sync_seq BIGINT NOT NULL DEFAULT nextval('sync_change_seq');

CREATE TABLE category_tombstones (
    id        UUID PRIMARY KEY,
    user_id   UUID   NOT NULL,
    sync_xid  xid8   NOT NULL DEFAULT pg_current_xact_id(),
    sync_seq  BIGINT NOT NULL DEFAULT nextval('sync_change_seq')
);

CREATE INDEX ix_accounts_sync     ON accounts (user_id, sync_xid, sync_seq);
CREATE INDEX ix_categories_sync   ON categories (user_id, sync_xid, sync_seq);
CREATE INDEX ix_transactions_sync ON transactions (user_id, sync_xid, sync_seq);
CREATE INDEX ix_category_tombstones_sync ON category_tombstones (user_id, sync_xid, sync_seq);

-- Stamps a row as changed. On update, only when a column the app syncs has changed: a balance update or a
-- no-op save does not bump the version, so it causes no false conflicts. One function per table, because
-- PL/pgSQL checks every column name it reads.
CREATE FUNCTION sync_bump() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.version := CASE WHEN TG_OP = 'UPDATE' THEN OLD.version + 1 ELSE 1 END;
    NEW.sync_xid := pg_current_xact_id();
    NEW.sync_seq := nextval('sync_change_seq');
    RETURN NEW;
END $$;

CREATE FUNCTION sync_keep() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.version := OLD.version;
    NEW.sync_xid := OLD.sync_xid;
    NEW.sync_seq := OLD.sync_seq;
    RETURN NEW;
END $$;

CREATE TRIGGER tr_accounts_sync_insert BEFORE INSERT ON accounts FOR EACH ROW EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_accounts_sync_change BEFORE UPDATE ON accounts FOR EACH ROW
    WHEN (ROW(NEW.name, NEW.type, NEW.currency, NEW.opening_balance, NEW.icon, NEW.color, NEW.archived, NEW.deleted_at)
          IS DISTINCT FROM
          ROW(OLD.name, OLD.type, OLD.currency, OLD.opening_balance, OLD.icon, OLD.color, OLD.archived, OLD.deleted_at))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_accounts_sync_same BEFORE UPDATE ON accounts FOR EACH ROW
    WHEN (ROW(NEW.name, NEW.type, NEW.currency, NEW.opening_balance, NEW.icon, NEW.color, NEW.archived, NEW.deleted_at)
          IS NOT DISTINCT FROM
          ROW(OLD.name, OLD.type, OLD.currency, OLD.opening_balance, OLD.icon, OLD.color, OLD.archived, OLD.deleted_at))
    EXECUTE FUNCTION sync_keep();

CREATE TRIGGER tr_categories_sync_insert BEFORE INSERT ON categories FOR EACH ROW EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_categories_sync_change BEFORE UPDATE ON categories FOR EACH ROW
    WHEN (ROW(NEW.name, NEW.type, NEW.parent_id, NEW.icon, NEW.color, NEW.archived)
          IS DISTINCT FROM ROW(OLD.name, OLD.type, OLD.parent_id, OLD.icon, OLD.color, OLD.archived))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_categories_sync_same BEFORE UPDATE ON categories FOR EACH ROW
    WHEN (ROW(NEW.name, NEW.type, NEW.parent_id, NEW.icon, NEW.color, NEW.archived)
          IS NOT DISTINCT FROM ROW(OLD.name, OLD.type, OLD.parent_id, OLD.icon, OLD.color, OLD.archived))
    EXECUTE FUNCTION sync_keep();

CREATE TRIGGER tr_transactions_sync_insert BEFORE INSERT ON transactions FOR EACH ROW EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_transactions_sync_change BEFORE UPDATE ON transactions FOR EACH ROW
    WHEN (ROW(NEW.type, NEW.amount, NEW.currency, NEW.source_account_id, NEW.destination_account_id, NEW.category_id,
              NEW.occurred_at, NEW.payee, NEW.note, NEW.deleted_at)
          IS DISTINCT FROM
          ROW(OLD.type, OLD.amount, OLD.currency, OLD.source_account_id, OLD.destination_account_id, OLD.category_id,
              OLD.occurred_at, OLD.payee, OLD.note, OLD.deleted_at))
    EXECUTE FUNCTION sync_bump();
CREATE TRIGGER tr_transactions_sync_same BEFORE UPDATE ON transactions FOR EACH ROW
    WHEN (ROW(NEW.type, NEW.amount, NEW.currency, NEW.source_account_id, NEW.destination_account_id, NEW.category_id,
              NEW.occurred_at, NEW.payee, NEW.note, NEW.deleted_at)
          IS NOT DISTINCT FROM
          ROW(OLD.type, OLD.amount, OLD.currency, OLD.source_account_id, OLD.destination_account_id, OLD.category_id,
              OLD.occurred_at, OLD.payee, OLD.note, OLD.deleted_at))
    EXECUTE FUNCTION sync_keep();

CREATE FUNCTION category_tombstone() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.user_id IS NOT NULL THEN
        INSERT INTO category_tombstones (id, user_id) VALUES (OLD.id, OLD.user_id)
        ON CONFLICT (id) DO UPDATE SET sync_xid = pg_current_xact_id(), sync_seq = nextval('sync_change_seq');
    END IF;
    RETURN OLD;
END $$;

CREATE TRIGGER tr_categories_tombstone AFTER DELETE ON categories FOR EACH ROW EXECUTE FUNCTION category_tombstone();
