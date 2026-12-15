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

## Configuration

Settings come from environment variables with local defaults; see `.env.example`.
