# Sync contract (Android app ↔ backend)

All endpoints need `Authorization: Bearer <access token>`. Money is a whole number of **minor units** (paise
for INR). Times are **epoch milliseconds, UTC**. Ids are UUIDs made on the phone and kept by the server.
System category ids are `UUID.nameUUIDFromBytes("system-category:" + TYPE + ":" + name.lowercase())`; the
server's 22 system categories use exactly these ids (migration V5). The phone never sends system categories;
pull never returns them.

## Item shapes (same both ways)

```jsonc
// account
{ "id": "uuid", "version": 3, "name": "HDFC", "type": "CASH|BANK|CARD|WALLET|LOAN|INVESTMENT",
  "currency": "INR", "openingBalance": 100000, "currentBalance": 87450, "icon": null, "color": "#1E88E5",
  "archived": false, "createdAt": 1796000000000, "updatedAt": 1796000000000, "deletedAt": null }
// category (user's own only)
{ "id": "uuid", "version": 1, "name": "Coffee", "type": "INCOME|EXPENSE", "parentId": "uuid or null",
  "icon": null, "color": null, "archived": false, "createdAt": 0, "updatedAt": 0, "deletedAt": null }
// transaction
{ "id": "uuid", "version": 2, "type": "INCOME|EXPENSE|TRANSFER", "amount": 12550, "currency": "INR",
  "sourceAccountId": "uuid|null", "destinationAccountId": "uuid|null", "categoryId": "uuid|null",
  "occurredAt": 1796000000000, "payee": "Cafe", "note": null,
  "createdAt": 0, "updatedAt": 0, "deletedAt": null }
```

On push the server ignores `createdAt`, `updatedAt`, `currentBalance` and a transaction's `currency` (it comes
from the accounts). `version` on push is **the server version the phone last saw**: 0 for a row the server has
never seen. Every real change on the server (from sync or the normal API) adds 1. Balance moves do not change an
account's version. Rules are the API's: income has only a destination, expense only a source, transfer both
(same currency, no category). Tags are not synced and are kept as they are on the server.

## POST /api/v1/sync/push

Body: `{ "accounts": [...], "categories": [...], "transactions": [...] }`, at most 500 of each. Send a delete as
the full row with `deletedAt` set. The server applies creates and edits first (parents before children), then
transactions, then deletes, each item on its own: one bad item does not block the others.

Answer: the same three lists, one result per item **in the order sent**:

```jsonc
{ "id": "uuid", "status": "ACCEPTED|CONFLICT|REJECTED", "code": "id-taken", "message": "…", "server": { …row… } }
```

- **ACCEPTED**: applied. Store `server` (its `version` especially). Also given when the version is stale but the
  row already equals the server's, so a retried push is safe.
- **CONFLICT**: the server row changed since your version. `server` is the current row. Pick a winner; to keep
  yours, push again with `version` = `server.version`. A category deleted on the server meanwhile answers
  CONFLICT, code `deleted`, with no `server`.
- **REJECTED**: breaks a rule (`code`: `invalid`, `not-found`, `id-taken`, `system-category`, `currency-locked`,
  `type-locked`, `deleted`, `name-taken`, `invalid-accounts`, …). Nothing changed; `server` is the current row if
  there is one.
- `server` is absent when the server has no row: a category deleted for good, or a delete of something it never had.
- Deleting an account or category that history still uses **archives** it instead: the answer is ACCEPTED with
  `server.archived = true` and no `deletedAt`.

## GET /api/v1/sync/pull?cursor=…&limit=500

Leave out `cursor` for a first full download (rows already deleted are left out). `limit` is 1 to 1000.

```jsonc
{ "accounts": [...], "categories": [...], "transactions": [...],
  "deletedCategoryIds": ["uuid"], "cursor": "1234:5678", "hasMore": false }
```

Store `cursor` after applying the page, and pull again while `hasMore` is true. Deleted accounts and transactions
arrive with `deletedAt` set; deleted categories arrive in `deletedCategoryIds`. The cursor is opaque. Only
committed changes are returned, so nothing is skipped when two devices write at once. After a push, pull to pick
up changes from other devices (your own come back too; their versions match what push returned).

## POST /api/v1/import/guest

One-time move of a guest's data into the account that just signed in. Body like push (versions ignored), at most
1,000 accounts, 1,000 categories and 5,000 transactions a call; send more in several calls, accounts and
categories first. Safe to repeat.

Statuses: **IMPORTED** (created; `code: "renamed"` when the name was taken and " (phone)" was added — store
`server.name`), **EXISTING** (imported before), **SKIPPED** (sent with `deletedAt`), **REJECTED** (as for push).
No budget or large-transaction alerts are sent for imported history. Then do a full pull (no cursor).
