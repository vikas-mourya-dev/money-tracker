# Money Tracker for Android

Native Kotlin + Jetpack Compose app. Package name and application id: `com.vbm.money.tracker`
(debug builds add `.debug`). The full plan lives in the
[Android app plan](https://claude.ai/artifact/4WAUhkGnDL9T7NYp8oiKi9).

This is milestone **M0, foundations**: project setup, the design system and the app shell.
Money features start in M1.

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
| `app` | Entry point, splash, bottom navigation, add sheet |
| `core:model` | Plain models shared by every module (appearance settings for now) |
| `core:designsystem` | Theme, 6 colour presets, light/dark/pure black, type, shapes, motion, scribble icons, shared components |
| `core:datastore` | Settings saved on the device (DataStore) |
| `feature:home` | Home (main tracker) |
| `feature:dashboard` | Dashboard |
| `feature:reports` | Reports |
| `feature:more` | Sources, categories, budgets, support entry points and appearance settings |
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
- **Motion** respects the system "remove animations" setting.
