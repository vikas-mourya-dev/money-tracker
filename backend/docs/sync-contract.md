# Sync contract (Android app ↔ backend)

All endpoints need `Authorization: Bearer <access token>`. Money is a whole number of **minor units** (paise
for INR). Times are **epoch milliseconds, UTC**. Ids are UUIDs made on the phone and kept by the server.
System category ids are `UUID.nameUUIDFromBytes("system-category:" + TYPE + ":" + name.lowercase())`; the
server's 29 system categories use exactly these ids (migrations V5 and V9; the list is under "System categories" below). The phone never sends system categories;
pull never returns them.

## Item shapes (same both ways)

```jsonc
// account
{ "id": "uuid", "version": 3, "name": "HDFC", "type": "CASH|BANK|CARD|WALLET|LOAN|INVESTMENT",
  "currency": "INR", "openingBalance": 100000, "currentBalance": 87450, "icon": null, "color": "#1E88E5",
  "archived": false, "createdAt": 1796000000000, "updatedAt": 1796000000000, "deletedAt": null }
// category (user's own only)
{ "id": "uuid", "version": 1, "name": "Coffee", "type": "INCOME|EXPENSE|TRANSFER|DEBT", "parentId": "uuid or null",
  "icon": null, "color": null, "archived": false, "createdAt": 0, "updatedAt": 0, "deletedAt": null }
// transaction
{ "id": "uuid", "version": 2, "type": "INCOME|EXPENSE|TRANSFER|LEND|BORROW", "amount": 12550, "currency": "INR",
  "sourceAccountId": "uuid|null", "destinationAccountId": "uuid|null", "categoryId": "uuid|null",
  "debtId": "uuid|null", "occurredAt": 1796000000000, "payee": "Cafe", "note": null,
  "createdAt": 0, "updatedAt": 0, "deletedAt": null }
// debt (money lent to or borrowed from a person)
{ "id": "uuid", "version": 1, "person": "Ravi", "direction": "LENT|BORROWED", "amount": 50000, "currency": "INR",
  "categoryId": "uuid of a DEBT category|null", "occurredAt": 1796000000000, "dueDate": "2027-01-31|null",
  "note": null, "settledAt": 1796000000000, "createdAt": 0, "updatedAt": 0, "deletedAt": null }
// category setting (one per category the user pinned or hid; system categories too)
{ "categoryId": "uuid", "version": 2, "pinned": true, "pinOrder": 0, "hidden": false, "updatedAt": 0 }
```

On push the server ignores `createdAt`, `updatedAt`, `currentBalance` and a transaction's `currency` (it comes
from the accounts). `version` on push is **the server version the phone last saw**: 0 for a row the server has
never seen. Every real change on the server (from sync or the normal API) adds 1. Balance moves do not change an
account's version. Rules are the API's: income has only a destination, expense only a source, transfer both
(same currency). A transfer's category is optional and must be a TRANSFER category. Tags are not synced and are
kept as they are on the server.

### Lending and borrowing

A **debt** records who and how much; it has **no account**. Money moves only through transactions that carry the
debt's id in `debtId`:

- **LEND**: money leaves an account (`sourceAccountId` only). Lending money, or paying back money you borrowed.
- **BORROW**: money arrives (`destinationAccountId` only). Borrowing money, or being paid back.

So recording "I lent Ravi ₹500 from Cash" is two items: a debt (LENT, 50000) and a LEND transaction of 50000 from
Cash with that `debtId`. A repayment of ₹200 is a BORROW transaction of 20000 into any account with the same
`debtId`. What is still owed = debt `amount` minus the sum of its repayments (BORROW transactions for a LENT
debt, LEND for a BORROWED one); the REST view `GET /api/v1/debts` returns it as `repaid` and `outstanding`. A debt
may exist with no transactions (an old debt where no money moves now). `settledAt` is set by the phone (or REST)
to mark a debt settled. LEND/BORROW need a `debtId` that belongs to the user and is not deleted, the account and
debt must share a currency, other types must not have a `debtId`, and the category is optional and of type DEBT
(when left out, the debt's category is used). LEND/BORROW are not income or expense: reports leave them out,
except cash flow, which shows them as a `lending` column and counts them in the running balance. They cannot
repeat (recurring rules refuse them). A debt that transactions still point at cannot be deleted (`debt-in-use`):
delete the transactions in the same push, or first.

### Category settings

`categoryPrefs` are the user's pinned (`pinOrder` ascending) and hidden categories, synced across devices. They are
keyed by `categoryId`; there is no delete: send `pinned: false, hidden: false` to clear. A category with no
setting is unpinned and shown. When a custom category is deleted for good its setting goes with it (it arrives in
`deletedCategoryIds`, drop the setting too).

## POST /api/v1/sync/push

Body: `{ "accounts": [...], "categories": [...], "transactions": [...], "debts": [...], "categoryPrefs": [...] }`,
at most 500 of each; every list is optional. Send a delete as the full row with `deletedAt` set. The server applies
account and category creates and edits first (parents before children), then debt creates and edits, then
transactions, then category settings, then deletes (categories, debts, accounts), each item on its own: one bad
item does not block the others.

Answer: the same five lists, one result per item **in the order sent** (a category setting's `id` is its
`categoryId`):

```jsonc
{ "id": "uuid", "status": "ACCEPTED|CONFLICT|REJECTED", "code": "id-taken", "message": "…", "server": { …row… } }
```

- **ACCEPTED**: applied. Store `server` (its `version` especially). Also given when the version is stale but the
  row already equals the server's, so a retried push is safe.
- **CONFLICT**: the server row changed since your version. `server` is the current row. Pick a winner; to keep
  yours, push again with `version` = `server.version`. A category deleted on the server meanwhile answers
  CONFLICT, code `deleted`, with no `server`.
- **REJECTED**: breaks a rule (`code`: `invalid`, `not-found`, `id-taken`, `system-category`, `currency-locked`,
  `type-locked`, `deleted`, `name-taken`, `invalid-accounts`, `debt-required`, `invalid-debt`, `debt-in-use`,
`category-type-mismatch`, `currency-mismatch`, …). Nothing changed; `server` is the current row if
  there is one.
- `server` is absent when the server has no row: a category deleted for good, or a delete of something it never had.
- Deleting an account or category that history still uses **archives** it instead: the answer is ACCEPTED with
  `server.archived = true` and no `deletedAt`.

## GET /api/v1/sync/pull?cursor=…&limit=500

Leave out `cursor` for a first full download (rows already deleted are left out). `limit` is 1 to 1000.

```jsonc
{ "accounts": [...], "categories": [...], "transactions": [...], "debts": [...], "categoryPrefs": [...],
  "deletedCategoryIds": ["uuid"], "cursor": "1234:5678", "hasMore": false }
```

Store `cursor` after applying the page, and pull again while `hasMore` is true. Deleted accounts, transactions and debts
arrive with `deletedAt` set; deleted categories arrive in `deletedCategoryIds`. The cursor is opaque. Only
committed changes are returned, so nothing is skipped when two devices write at once. After a push, pull to pick
up changes from other devices (your own come back too; their versions match what push returned).

## POST /api/v1/import/guest

One-time move of a guest's data into the account that just signed in. Body like push (versions ignored), at most
1,000 accounts, 1,000 categories, 5,000 transactions, 1,000 debts and 1,000 category settings a call; send more
in several calls, accounts, categories and debts first. Safe to repeat.

Statuses: **IMPORTED** (created; `code: "renamed"` when the name was taken and " (phone)" was added — store
`server.name`), **EXISTING** (imported before), **SKIPPED** (sent with `deletedAt`), **REJECTED** (as for push).
No budget or large-transaction alerts are sent for imported history. Then do a full pull (no cursor).

## System categories

Ids are `nameUUIDFromBytes` as above. Icons and colours are the server's defaults.

| Type | Name | Icon | Colour |
|---|---|---|---|
| TRANSFER | Savings | piggy-bank | #2E7D32 |
| TRANSFER | Investment | chart-line | #1565C0 |
| TRANSFER | Credit card bill | credit-card | #6A1B9A |
| TRANSFER | Cash withdrawal | wallet | #EF6C00 |
| DEBT | Friends | users | #00897B |
| DEBT | Family | home-heart | #D81B60 |
| DEBT | Personal loan | landmark | #5D4037 |

The 22 INCOME and EXPENSE categories are unchanged (seeded in V3, ids remapped in V5).

## REST equivalents

- `GET/POST /api/v1/debts`, `GET/PUT/DELETE /api/v1/debts/{id}` (amounts in rupees, `includeSettled=true` to list
  settled ones).
- `GET /api/v1/categories/prefs`, `PUT /api/v1/categories/{id}/prefs` with `{ "pinned", "pinOrder", "hidden" }`.
- `POST /api/v1/categories` accepts `type` TRANSFER and DEBT for custom transfer and lending categories.
