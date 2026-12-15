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
written to a `sync_outbox` table in the same transaction, so signing in later (M3) can push
it all to the backend. Ids are UUIDs made on the phone, money is stored in paise.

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
| `core:data` | Repositories with validation and guest limits; the only way features touch data |
| `core:designsystem` | Theme, 6 colour presets, light/dark/pure black, type, shapes, motion, scribble icons, shared components |
| `core:datastore` | Settings saved on the device (DataStore) |
| `feature:home` | Home: balance, quick add, search and filters, list by day, swipe to delete with undo |
| `feature:transactions` | Add and edit sheet: keypad with sums, category, source, date, note |
| `feature:sources` | Sources (cash, bank, card, wallet): balances, default pay-from and receive-into |
| `feature:categories` | Built-in and custom categories with icon and colour picker |
| `feature:onboarding` | First-run intro and "start as guest" |
| `feature:dashboard` | Net worth, month summary, spending donut, daily bars, insights |
| `feature:reports` | Week, month, year or custom periods; income vs spending, categories, sources, 12-month trend, CSV export |
| `feature:more` | Links to sources and categories, appearance settings, budgets and support (coming) |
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
