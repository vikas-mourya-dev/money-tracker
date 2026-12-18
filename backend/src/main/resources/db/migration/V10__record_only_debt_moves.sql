-- A lend or borrow may be a plain record ("just so I don't forget"): no account, so no balance moves.
ALTER TABLE transactions DROP CONSTRAINT ck_transactions_accounts;
ALTER TABLE transactions ADD CONSTRAINT ck_transactions_accounts CHECK (
    (type = 'INCOME'   AND source_account_id IS NULL     AND destination_account_id IS NOT NULL) OR
    (type = 'EXPENSE'  AND source_account_id IS NOT NULL AND destination_account_id IS NULL) OR
    (type = 'TRANSFER' AND source_account_id IS NOT NULL AND destination_account_id IS NOT NULL
                       AND source_account_id <> destination_account_id) OR
    (type = 'LEND'     AND destination_account_id IS NULL AND debt_id IS NOT NULL) OR
    (type = 'BORROW'   AND source_account_id IS NULL      AND debt_id IS NOT NULL));
