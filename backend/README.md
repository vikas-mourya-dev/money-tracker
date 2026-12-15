# Money Tracker backend

Spring Boot REST API for the Money Tracker Android app: Postgres for data, Flyway for the schema and seed data.

## Requirements

- Java 21 or newer
- Docker Desktop (runs Postgres and Mailpit locally, and the tests)

Maven is not needed: use the wrapper (`mvnw.cmd` on Windows, `./mvnw` on macOS and Linux).

## Run locally

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Spring Boot starts `compose.yaml` for you (Postgres 17 and Mailpit), runs the Flyway migrations, and serves:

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
| `common` | Error handling (RFC 9457 problem details), OpenAPI config, shared web pieces | 1 |
| `auth` | Sign-up, login, Google sign-in, JWT, email verification, password reset | 2 |
| `user` | Profile, preferences, default source and destination, role admin | 2 |
| `notification` | Email outbox and templates | 2 |
| `account` | Money sources (cash, bank, card, wallet) | 3 |
| `category` | System and custom categories | 3 |
| `transaction` | Income, expense and transfer | 3 |
| `budget`, `recurring` | Budgets with alerts, recurring transactions | 4 |
| `dashboard`, `report` | Dashboard summary, reports and export | 5 |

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

CSV import columns (header row required, any order): `date` (`2026-12-01`, `2026-12-01 18:30` in your timezone, or ISO with offset), `type`, `amount`, `from_account`, `to_account` (or a single `account`), `category`, `payee`, `note`, `tags` (separated by `|`). Without a type, a negative amount is an expense and a positive one is income.

## Configuration

Settings come from environment variables with local defaults; see `.env.example`.
