# Money Tracker backend

Spring Boot REST API for the Money Tracker Android app: Postgres for data, Flyway for the schema and seed data.

## Requirements

- Java 17 or newer (the app uses Spring Boot 2.7 so that it runs on Tomcat 9)
- Docker Desktop (runs Postgres and Mailpit locally, and the tests)

Maven is not needed: use the wrapper (`mvnw.cmd` on Windows, `./mvnw` on macOS and Linux).

## Run locally

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Start Postgres 17 and Mailpit first with `docker compose up -d`. The app then runs the Flyway migrations and serves:

| What | URL |
| --- | --- |
| Ping | http://localhost:8080/api/v1/ping |
| Health | http://localhost:8080/actuator/health |
| Swagger UI | http://localhost:8080/swagger-ui |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Mailpit (caught emails) | http://localhost:8025 |

To run against a throwaway database instead, start `TestMoneyTrackerApplication` from your IDE (in `src/test`).

## Test

```bash
./mvnw test
```

Tests start a real Postgres with Testcontainers, so Docker must be running.

## Project layout

One package per feature under `com.moneytracker`:

| Package | Holds | Phase |
| --- | --- | --- |
| `common` | Error handling (RFC 9457 problem details), security, rate limits, request ids, OpenAPI config | 1, 6 |
| `auth` | Sign-up, login, Google sign-in, JWT, email verification, password reset | 2 |
| `user` | Profile, preferences, default source and destination, role admin | 2 |
| `notification` | Email outbox and templates | 2 |
| `account` | Money sources (cash, bank, card, wallet) | 3 |
| `category` | System and custom categories | 3 |
| `transaction` | Income, expense, transfer, lend and borrow | 3 |
| `budget`, `recurring` | Budgets with alerts, recurring transactions | 4 |
| `dashboard`, `report` | Dashboard summary, reports, CSV/PDF export, summary emails | 5 |
| `privacy` | Download all your data, delete your account | 6 |
| `sync` | Offline sync and guest import for the Android app | M3 |
| `support` | Help and support tickets | M4 |
| `debt` | Lending and borrowing (debts settled through LEND/BORROW transactions) | M5 |

## Database

Migrations live in `src/main/resources/db/migration`:

- `V1__init_schema.sql`: every table for the planned features
- `V2__seed_roles_permissions.sql`: roles USER, ADMIN, SUPPORT and their permissions
- `V3__seed_default_categories.sql`: 6 income and 16 expense system categories

Never edit a migration that has run; add a new `V4__...sql` instead.

## Authentication

Every endpoint except sign-up, login and the public docs needs `Authorization: Bearer <accessToken>`.

| Flow | Endpoint |
| --- | --- |
| Sign up (sends a verification email) | `POST /api/v1/auth/signup` |
| Log in | `POST /api/v1/auth/login` |
| Sign in with Google (ID token from the Android app) | `POST /api/v1/auth/google` |
| New tokens from a refresh token | `POST /api/v1/auth/refresh` |
| Log out this device / every device | `POST /api/v1/auth/logout`, `POST /api/v1/auth/logout-all` |
| Verify email (code or link) | `POST /api/v1/auth/verify-email`, `GET /api/v1/auth/verify-email?token=` |
| Forgot / reset password | `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password` |
| Profile, preferences, change password | `GET/PATCH /api/v1/me`, `GET/PUT /api/v1/me/preferences`, `PUT /api/v1/me/password` |
| Admin: users, roles, audit log | `GET /api/v1/admin/users`, `PATCH /api/v1/admin/users/{id}`, `GET /api/v1/admin/roles`, `GET /api/v1/admin/audit-log` |

How it works:

- Access tokens are RS256 JWTs valid for 15 minutes, carrying the user's roles and permissions. Refresh tokens last 30 days, are stored only as hashes, and rotate on every use; reusing an old one signs that login out.
- Changing a password, "log out everywhere", or an admin changing a user's roles or status invalidates existing access tokens at once.
- Five wrong passwords lock the account for 15 minutes.
- Permissions are checked with `@PreAuthorize("hasAuthority('...')")`. Roles: USER (own money data), ADMIN (plus user and role management), SUPPORT (read-only users and audit log).
- To become admin, set `APP_ADMIN_EMAILS` to your email; the role is granted at sign-up or on the next start.
- Emails are written to an outbox table and sent every few seconds with retries. Locally, read them in Mailpit at http://localhost:8025.

### Google sign-in setup

1. In Google Cloud Console, create an OAuth client of type **Web application** (the Android app passes its id to Credential Manager as the server client id) and an **Android** client with your app's package name and SHA-1.
2. Set `APP_GOOGLE_CLIENT_IDS` to the Web client id.
3. The app sends the Google ID token to `POST /api/v1/auth/google`. The backend checks its signature against Google's keys, the issuer, the audience and expiry; it links to an existing account with the same email, or creates one.

## Money features

| Area | Endpoints |
| --- | --- |
| Accounts (money sources) | `GET/POST /api/v1/accounts`, `GET/PUT/DELETE /api/v1/accounts/{id}`, `GET /api/v1/accounts/{id}/balance-history?from=&to=` |
| Default source, destination and categories | `GET/PUT /api/v1/me/defaults` |
| Categories | `GET/POST /api/v1/categories`, `PUT/DELETE /api/v1/categories/{id}` |
| Transactions | `GET/POST /api/v1/transactions`, `GET/PUT/DELETE /api/v1/transactions/{id}`, `POST /api/v1/transactions/bulk`, `GET /api/v1/transactions/tags` |
| CSV | `GET /api/v1/transactions/export`, `POST /api/v1/transactions/import` (multipart `file`, `dryRun=true` to check first) |
| Receipts | `GET/POST /api/v1/transactions/{id}/attachments`, `GET/DELETE /api/v1/transactions/{id}/attachments/{attachmentId}` |
| Budgets | `GET/POST /api/v1/budgets`, `PUT/DELETE /api/v1/budgets/{id}`, `GET /api/v1/budgets/status`, `GET /api/v1/budgets/{id}/status` |
| Recurring | `GET/POST /api/v1/recurring`, `GET/PUT/DELETE /api/v1/recurring/{id}`, `GET /api/v1/recurring/upcoming?days=30` |
| In-app notifications | `GET /api/v1/notifications`, `GET /api/v1/notifications/unread-count`, `POST /api/v1/notifications/{id}/read`, `POST /api/v1/notifications/read-all` |

Rules worth knowing:

- **INCOME** has only a destination account, **EXPENSE** only a source, **TRANSFER** both (different accounts, same currency, no category). A missing account or category falls back to your defaults.
- Every create, edit and delete moves account balances in the same database transaction, using atomic SQL updates.
- Deleting an account or category that is in use archives it instead, so history stays intact. Archived ones cannot take new transactions.
- Accounts, categories, transactions, budgets and recurring rules accept an optional client-chosen `id`; sending the same create twice returns the first result (safe retries for the offline Android app).
- Budgets cover a category and its subcategories (or all spending). Alerts fire once per budget, period and level (your threshold, then 100%): always in the app, and by email when your address is verified and budget emails are on.
- Recurring rules run every minute, catch up after downtime (up to 60 occurrences), never create the same occurrence twice, pause themselves if an account is archived, and send a reminder a day before an expense.
- Receipts are stored on disk under `APP_STORAGE_DIR` (default `./data/files`): JPEG, PNG, WebP, HEIC or PDF, up to 10 MB, 5 per transaction.

## Dashboard and reports

| Area | Endpoints |
| --- | --- |
| Dashboard | `GET /api/v1/dashboard?month=2026-12` (defaults to this month) |
| Reports | `GET /api/v1/reports` lists them; `GET /api/v1/reports/{type}?from=&to=` runs one |
| Report files | `GET /api/v1/reports/{type}/export?format=csv` or `format=pdf` with the same parameters |

The dashboard returns, in one call: total balance and accounts, this month's income, spending and net next to last month's (with the change in spending as a percentage), the top five spending categories, spending per day, budget statuses, the last ten transactions, recurring items due in the next seven days and the unread notification count.

Report types: `spending-by-category` (`categoryType=EXPENSE|INCOME`, `rollup=false` to keep subcategories apart), `income-vs-expense` and `cash-flow` (`groupBy=DAY|WEEK|MONTH|YEAR`; cash flow adds the running balance), `account-balances`, `payees` (`limit=`), `tags`, `budget-performance`. Every report has the same shape (`columns`, `rows`, `totals`), so the app can draw any of them as a table or chart. Dates are inclusive and in your timezone; amounts are in your base currency. Transfers never count as income or spending.

Emails from these features:

- **Summary**: monthly on the 1st (default) or weekly on Mondays, from 08:00 in your timezone, for the period just ended. Set `summaryEmailFrequency` to `NONE`, `WEEKLY` or `MONTHLY` in `/api/v1/me/preferences`.
- **New sign-in**: when you sign in on a device name the account has not used before (in the app, and by email when your address is verified). Turn off with `notifyNewDeviceLogin`.

## Sync for the Android app

`POST /api/v1/sync/push`, `GET /api/v1/sync/pull?cursor=` and `POST /api/v1/import/guest` keep the phone's offline copy in step with the server: versions catch conflicting edits, the cursor returns only committed changes, deletes included, and guest data moves into a new account in one call. Money is in paise and times in epoch milliseconds. Full contract: [docs/sync-contract.md](docs/sync-contract.md).

Lending and borrowing: `/api/v1/debts` records who owes what; money moves through `LEND` and `BORROW` transactions that carry the `debtId`. Transfers may carry a TRANSFER category (Savings, Investment, Credit card bill, Cash withdrawal or your own). Pinned and hidden categories: `/api/v1/categories/prefs`. All of them sync.

## Help and support

`POST /api/v1/support/tickets` with `{kind: QUESTION|BUG|FEATURE, subject (≤120), message (≤4000), appVersion, device, logs (≤20 KB, optional)}` answers 201 `{id, createdAt}` and emails every ADMIN. `GET /api/v1/support/tickets` lists your own. Admins and SUPPORT staff (`support:manage`) use `GET /api/v1/admin/support/tickets?status=OPEN`, `GET /api/v1/admin/support/tickets/{id}` (with logs) and `PATCH` with `{status: OPEN|CLOSED}`. Ten tickets an hour per user.

## Your data

- `GET /api/v1/me/export` downloads everything the account holds as one JSON file (no password or token hashes).
- `DELETE /api/v1/me` deletes the account and all of its data and receipts for good. Send `{"password": "..."}`, or `{"confirm": "DELETE"}` for an account that only uses Google sign-in. The audit log keeps a line that an account was deleted, without personal details.

CSV import columns (header row required, any order): `date` (`2026-12-01`, `2026-12-01 18:30` in your timezone, or ISO with offset), `type`, `amount`, `from_account`, `to_account` (or a single `account`), `category`, `payee`, `note`, `tags` (separated by `|`). Without a type, a negative amount is an expense and a positive one is income.

## Configuration

Settings come from environment variables with local defaults; see `.env.example`.

## Security and limits

- Every response has an `X-Request-Id` header (your own is kept if you send a safe one), and every log line carries it. A 500 error includes `requestId`, so a user's report can be found in the logs.
- Requests are limited per client IP: 10 a minute to each `/api/v1/auth/...` endpoint and 300 a minute to the rest of the API (`APP_RATE_LIMIT_AUTH`, `APP_RATE_LIMIT_API`, `APP_RATE_LIMIT_ENABLED`). Over the limit the API answers 429 with `Retry-After`. Counters live in memory, which suits one app instance; with several, limit at the proxy or move the counters to Redis.

## Run on Tomcat on your PC

The build makes `target/money-tracker.war` for Tomcat 9, served at `http://localhost:8080/money-tracker`. Step-by-step guide for Windows, with Postgres, token keys, Gmail and Google sign-in: [docs/run-on-tomcat.md](docs/run-on-tomcat.md). Templates are in `tomcat/`.

## Deploy

The `prod` profile (`SPRING_PROFILES_ACTIVE=prod`) turns off the local compose services, refuses to start without JWT keys, hides Swagger unless `APP_DOCS_ENABLED=true`, trusts `X-Forwarded-*` from the reverse proxy, writes JSON logs (`LOG_FORMAT`, default `ecs`), and requires STARTTLS for SMTP.

On one Linux server with Docker:

1. Copy the `backend` folder to the server and create `.env.prod` from `.env.prod.example`.
2. Make the token keys and put them in `.env.prod` (replace line breaks with `\n`):
   ```bash
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
   openssl rsa -in jwt-private.pem -pubout -out jwt-public.pem
   awk 'NF {printf "%s\\n", $0}' jwt-private.pem   # value for APP_JWT_PRIVATE_KEY
   ```
3. Start it: `docker compose -f compose.prod.yaml --env-file .env.prod up -d --build`.
4. Put HTTPS in front of `127.0.0.1:8080`, for example with Caddy: `api.your-domain { reverse_proxy 127.0.0.1:8080 }`.
5. Check `https://api.your-domain/actuator/health` returns `{"status":"UP"}`.

Backups: the `backup` service writes a `pg_dump` to `./backups` every day and keeps 14 days (`BACKUP_KEEP_DAYS`). Copy that folder somewhere off the server as well. Receipts live in the `files` volume; back that up too. To restore: `docker compose -f compose.prod.yaml exec -T postgres pg_restore --clean --if-exists -U moneytracker -d moneytracker < backups/<file>.dump`.

Updating: pull the new code and run step 3 again. Flyway applies new migrations on start.

API description: `docs/openapi.json` (regenerate with `./mvnw test -Dtest=OpenApiDocTests -Dopenapi.write=true`), or `/swagger-ui` when docs are on.
