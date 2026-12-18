# Money Tracker for Android

Native Kotlin + Jetpack Compose app. Package name and application id: `com.vbm.money.tracker`
(debug builds add `.debug`). The full plan lives in the
[Android app plan](https://claude.ai/artifact/4WAUhkGnDL9T7NYp8oiKi9).

Done so far: **M0, foundations** (project setup, design system, app shell), **M1, offline
core and guest mode** (local database, sources, custom categories, the add sheet and the Home
list) and **M2, dashboard and reports** (charts, breakdowns, insights and CSV export). Everything works offline; sign-in and sync with the backend come in M3.

## Guest mode

Without signing in, data is kept in a local SQLite database (`guest.db`, through Room) with
these limits: 3 sources, 5 custom categories and 90 days of reports. Every change is also
written to a `sync_outbox` table in the same transaction, so signing in later can push
it all to the backend. Ids are UUIDs made on the phone, money is stored in paise.

## Signing in and sync

- Sign in with email and password or Google. Tokens are kept in DataStore, encrypted with an
  Android Keystore key. A 401 refreshes the access token once; a failed refresh signs out.
- After the first sign-in, a phone with guest data asks to **move it into the account**
  (`POST /api/v1/import/guest`, renamed duplicates get " (phone)") or **start fresh**.
- Sync pushes the outbox (`/api/v1/sync/push`, 500 per kind) and pulls changes since the last
  cursor (`/api/v1/sync/pull`). WorkManager runs it hourly and a few seconds after each change.
  Conflicts go to the newer edit (by `updatedAt`); refused rows stay on the phone and are counted
  in More. Signing out clears the phone's copy. The contract is in `backend/docs/sync-contract.md`.

## Budgets and recurring

- Budgets are kept in Room (database version 2, migrated automatically from 1) and their progress is
  worked out on the phone, so it works offline. A category budget also counts its subcategories.
  Signed in, changes go to `/api/v1/budgets` first; a guest gets one budget on all spending, and it
  moves to the account with the rest of the guest data.
- Recurring rules need an account, because the server adds their transactions on schedule
  (`/api/v1/recurring`); the phone gets them with the next sync.

## Lending, pins and transfer categories

- A debt (lent or borrowed) has no source of its own. The money moves through LEND (money out) and
  BORROW (money in) transactions that point at it, so balances stay right and reports don't count it
  as spending or income. Room is at version 4 (automatic migrations from 1).
- Pinned and hidden categories live in `category_prefs` and sync as `categoryPrefs`. Transfers can
  carry a TRANSFER category; built-in ones are seeded on every open, so updates add new ones.

## Notifications and app lock

- No push service is used. After each background sync the app reads the server's alerts
  (`/api/v1/notifications`) and shows new unread ones as phone notifications, with a channel each
  for budgets, bills and account security. The first check after sign-in shows nothing old.
- App lock uses `BiometricPrompt` (fingerprint, face or the screen lock). It locks at a cold start
  and after the app sat in the background for the chosen time, and hides the app in recent apps.

### Settings in `local.properties` (not committed)

```properties
# Where the backend runs. Debug defaults to http://10.0.2.2:8080/money-tracker/ (the emulator's host).
moneytracker.serverAddress=http://192.168.1.20:8080/money-tracker/
# The Web client id from Google Cloud; the Google button is hidden when this is empty.
moneytracker.googleWebClientId=1234-abc.apps.googleusercontent.com
```

To sign release builds for Play, add your upload keystore (without it, release builds use the
debug key, which is fine for trying on a phone):

```properties
moneytracker.signing.storeFile=C:/keys/money-tracker-upload.jks
moneytracker.signing.storePassword=...
moneytracker.signing.keyAlias=upload
moneytracker.signing.keyPassword=...
```

The server address can also be changed in the app (sign-in screen or More). Plain `http` is
allowed because the backend runs on a home PC without TLS; anyone on the same network can read
that traffic, so use `https` if the server is ever reachable from outside.

## Requirements

- JDK 21
- Android SDK with platform `android-37.2` (Android Studio installs it when asked)
- Min SDK 26 (Android 8.0)

## Common tasks

```bash
./gradlew assembleDebug             # build the debug app
./gradlew installDebug              # install on a connected phone or emulator
./gradlew testDebugUnitTest         # unit tests, including the screenshot tests
./gradlew lintDebug                 # Android lint
./gradlew recordRoborazziDebug      # re-record screenshots after a UI change
./gradlew verifyRoborazziDebug      # compare UI with the recorded screenshots
```

Screenshots render on the JVM with Robolectric and Roborazzi, so no emulator is needed. The
recorded images live in each module's `screenshots/` folder.

## Modules

| Module | What it holds |
| --- | --- |
| `app` | Entry point, splash, onboarding gate, bottom navigation, add sheet host |
| `core:model` | Plain models shared by every module (money types, appearance, guest limits) |
| `core:database` | Room database, DAOs, built-in categories seeded on first launch, sync outbox |
| `core:data` | Repositories with validation and guest limits, session, sync engine, guest import; the only way features touch data |
| `core:designsystem` | Theme, 6 colour presets, light/dark/pure black, type, shapes, motion, scribble icons, shared components |
| `core:datastore` | Settings and the encrypted sign-in session (DataStore, Android Keystore) |
| `core:network` | Retrofit and OkHttp client for the backend: auth, sync and guest import, token refresh |
| `feature:home` | Home: balance, quick add, search and filters, list by day, swipe to delete with undo |
| `feature:transactions` | Add and edit sheet: keypad with sums, category, source, date, note |
| `feature:sources` | Sources (cash, bank, card, wallet): balances, default pay-from and receive-into |
| `feature:categories` | Built-in and custom categories with icon and colour picker |
| `feature:auth` | Sign in, create account, Google, forgot password, move guest data |
| `feature:settings` | Profile, password, app lock, phone notifications, email alerts, export and delete your data |
| `feature:support` | FAQ, contact form (questions, bugs, ideas) with optional diagnostics, what's new, privacy |
| `feature:onboarding` | First-run intro and "start as guest" |
| `feature:dashboard` | Net worth, budget bars, payments coming up this week, month summary, spending donut, daily bars, insights |
| `feature:reports` | Week, month, year or custom periods; income vs spending, categories, sources, 12-month trend, CSV and PDF export |
| `feature:debts` | Money lent to and borrowed from people: what's still owed, repayments, due dates |
| `feature:planning` | Budgets (week, month or year, per category or all spending, alert level) and recurring rules with what's coming up |
| `feature:more` | Links to sources and categories, account and sync, appearance settings, budgets and support (coming) |
| `build-logic` | Gradle convention plugins shared by the modules |

## Design system notes

- **Colour themes:** Mint, Ocean, Sunset, Grape, Graphite and Rose, each built from one seed
  colour. A unit test checks every theme in light, dark and pure black meets WCAG AA contrast.
  Android 12+ can use wallpaper colours instead.
- **Money colours** (income green, expense red) stay fixed across themes.
- **Scribble icons** are drawn in code from simple shapes and roughened with seeded noise, so
  they look hand-drawn but identical on every launch. `ScribbleIcons.forKey()` maps the icon
  keys the backend stores on categories to drawings. `DrawInScribbleIcon` animates the pen
  stroke, for example when a tab is selected.
- **Charts** (`core:designsystem/chart`) are drawn on a Compose Canvas with no chart library:
  a donut, grouped bars and share bars. They draw in once, and every chart has a TalkBack
  description plus a list of the same numbers beside it.
- **Motion** respects the system "remove animations" setting.
