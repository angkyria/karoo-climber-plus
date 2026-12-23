# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

"Climber+" (`com.hazzus.karooclimber`) — a floating climb-overlay extension for
Hammerhead Karoo 2/3 bike computers, built on the karoo-ext API. Single Android
app module (`app/`), Kotlin, minSdk 26.

## Commands

Java is not on PATH — every gradle/adb-signing invocation needs:

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
```

- Build:      `./gradlew assembleDebug` → `app/build/outputs/apk/debug/karoo-climber-plus-debug.apk`
- Tests:      `./gradlew testDebugUnitTest` (JVM-only; all logic tests live here)
- Single test: `./gradlew testDebugUnitTest --tests "com.hazzus.karooclimber.ClimbEngineTest"`
- Release:    `./gradlew assembleRelease` → signed `karoo-climber-plus.apk`; signing reads
  gitignored `keystore.properties` (keystore at `~/keystores/karoo-climber-plus.jks`)
- Publish:    push tag `v<versionName>` (must match `app/build.gradle.kts`) →
  `.github/workflows/release.yml` tests, builds and attaches the APK +
  karoo-ext `manifest.json` to a GitHub release (secrets: `KEYSTORE_BASE64`,
  `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Release asset names feed
  `MANIFEST_URL` in the AndroidManifest — keep them stable.
- Install:    `adb install -r app/build/outputs/apk/debug/karoo-climber-plus-debug.apk`
  (debug and release have different signatures — switching requires uninstall)

`karoo-ext` resolves via JitPack (`com.github.hammerheadnav:karoo-ext`) — no GitHub PAT,
despite what upstream docs say.

## Device workflow (no emulator path)

karoo-ext binds to Karoo OS services, so integration only works on a real device —
that's why all math is unit-tested off-device. On-desk verification uses **Demo mode**
(settings toggle) which feeds a canned 5 km two-climb route (`debug/DemoData.kt`) with
synthetic progress looping at 15 m/s (`ClimberExtension`).

- Crash logs: `adb logcat -d | grep -A 30 "FATAL EXCEPTION"`
- Extension binding check: logcat lines `HHApp: Extensions: ... connected` and
  `ClimberExtension: Karoo system connected=true`
- Screenshots for visual checks: `adb exec-out screencap -p > file.png`
  (wake first: `adb shell input keyevent KEYCODE_WAKEUP`)

## Architecture

Data flows one way: karoo-ext events → repos → pure engine → overlay window.

- **`ClimberExtension`** (KarooExtension service, entry point): owns the
  `KarooSystemService` connection, wires everything, combines flows
  (route, distance-to-destination, settings, ride state, demo progress) at ~1 Hz and
  drives `OverlayController.show/hide`. Also reconciles `OnStreamState` consumers for
  whichever system data fields are configured (`reconcileSysStreams`).
- **`data/`** — `NavigationRepo` normalizes `OnNavigationState` (route or destination
  navigation) into `RouteData`; `ProgressRepo` streams `DISTANCE_TO_DESTINATION`;
  progress along route = `totalDistance − distanceToDestination`.
  `ElevationProfile` decodes Karoo's elevation polyline — **pairs of
  (distance, elevation), Google polyline, precision 1 (factor 10)**, unlike the route
  polyline (precision 5). `ClimbEngine` is pure logic: always returns
  `ClimbUiState.Shown` when a route exists (`active` set only inside the climb's
  trigger window), with GPS-noise hysteresis around the trigger boundary.
  During a reroute (`rejoinDistance` set) Karoo counts `climbs` from where it computed
  the new way, while `routeDistance` and the elevation stay the route's: `RouteMapper`
  keeps the two lists apart, and `ClimbEngine` takes off the distance ridden since, with
  no profile. Just after a new way appears, a progress step > 60 m is Karoo switching
  ways, not riding. A climb counts as done only when ridden over: landing > 200 m
  further on does not tick it off.
- **`overlay/`** — `OverlayController` owns the `TYPE_APPLICATION_OVERLAY` window
  (ki2 pattern: SYSTEM_ALERT_WINDOW permission + foreground service keepalive) and
  sizes it per `ViewModeMachine.PanelSize` (CHIP / EXPANDED drawer / FULL 92%).
  `ClimbOverlayView` is a single Canvas view rendering all states: chip variants,
  climb profile (cached per-climb geometry + fixed 100 m color chunks; silhouette
  `Path` rebuilt only when the visible window changes — battery matters on Karoo 2),
  next-500 m tile strip, climbs list, 2×2 data-field grid. Profile colors, strip,
  GRADE and MAX AHEAD all read `data/ClimbTiles` (pure): 100 m pieces fixed to the road
  from the climb's foot, so they always agree. Don't cut tiles from the rider's position.
  Heights come from `data/ProfileScale` (pure): the whole climb in the full view, the
  visible stretch in the remaining and preview views (3% floor, so gentle road stays gentle).
  `ViewModeMachine` holds display mode (Base/Alt/Preview round-robin) and panel size;
  gestures: tap = expand chip / cycle modes, swipe up/down = resize, drag scrolls the
  full-screen list. Hardware buttons: the window is key-focusable except in CHIP;
  bottom-left (KEYCODE_BACK) = shrink one step, the other three keys are replayed to
  Karoo OS via `PerformHardwareAction` (physical presses only — virtual ones would
  loop back into the focused overlay).
- **Workout+ neighbor** (`overlay/Neighbor.kt`, `NeighborLink`): shares the screen
  with Workout+ (com.angkyria.karooworkout) by broadcast — bottom chips side by side
  (Climber+ left), a chip yields to the other's drawer / full page, two panels follow
  Workout+'s priority setting (default: Workout+). Yielding keeps the window, invisible
  and untouchable (the view owns the ViewModeMachine). Same file in Workout+ — keep in step.
- **`settings/`** — DataStore-backed `SettingsRepo`; `ClimbField` enum doubles as
  climb-derived fields (no `dataTypeId`) and Karoo system stream fields (with one).
  Compose UI only in `SettingsActivity` — the overlay deliberately avoids Compose.
- **`palette/GradePalettes`** — band values copied from Barberfish (Apache-2.0,
  attributed in NOTICE); palettes without negative bands fall back to
  `descentColor` for downhill chunks.
- **Elevation history field** (`field/`, `data/ElevationHistory*`, `data/HistoryGate`):
  a graphical karoo-ext data field (`ElevationHistoryField`, typeId
  `elevation-history`, declared in `extension_info.xml`, registered via
  `ClimberExtension.types`) showing the ride's elevation so far, colored by grade.
  - Recording: `ElevationHistoryRepo` records `DISTANCE` + `PRESSURE_ELEVATION_CORRECTION`
    (+ `ELEVATION_GAIN`) only while `HistoryGate` says so: the field is on a page
    of the active ride profile (`ActiveRideProfile`) or a view is running; in demo
    mode the demo ticker feeds it instead.
  - Model: `ElevationHistory` keeps 10 m bin points; `HistorySnapshot` derives the
    ±25 m smoothing, frozen 100 m grades and min/max lazily.
  - Drawing: `HistoryGraphLayout` (pure) builds a `HistoryFrame` (steepest chunk per
    pixel column, tops in quarter pixels), and `HistoryGraphRenderer` paints it as
    one antialiased outline filled from a one-color-per-column strip.
- **`ui/`**: unit formatting (`Units.kt`) and the IBM Plex loader (`KarooFonts`),
  shared by the overlay and the field.

## Conventions / gotchas

- UI text on the overlay is unitless by design (native-Climber parity): distances as
  `1.4` (km) or `400` (m), grades bare numbers, Hammerhead glyphs (`ic_dist_to`,
  `ic_elev_gain`, `ic_done` vector drawables) instead of unit labels. Overlay text
  uses the Karoo's native IBM Plex Sans loaded from `/system/fonts`.
- `OverlayController.show()` must not trigger `updateViewLayout` before `addView` —
  the relayout hook is attached only after the window exists (past crash).
- WindowManager calls are main-thread; the extension scope runs on
  `Dispatchers.Main.immediate`.
- `ClimbEngineTest` uses its own route fixture on purpose — keep it decoupled from
  `DemoData`, which changes freely for demo UX.
- Visual/native-design references live in the README screenshot table (`docs/img/`).
- karoo-ext calls `DataTypeImpl.startView` on a binder thread, and
  `ViewEmitter.updateView` silently drops a frame sent < 900 ms after the last
  one. The field paces itself (`FramePacer`: every 5 s, skips identical frames).
  The drop is only logged through Timber, and the app plants no tree, so it never
  shows in logcat.
- Field bitmaps travel through binder: RGB_565, ≤ 300 KB
  (`HistoryGraphLayout.bitmapScale`). Bigger fields render scaled down and the
  `ImageView` stretches them.
- The field sends `UpdateGraphicConfig(showHeader = false)` for page-editor
  previews too: with Karoo's header left on, the bitmap drawn for the whole
  `viewSize` is squeezed into the strip under it.
- Don't draw the history as separate 1 px bars: every slope turns into stair
  steps, worst where the bitmap is stretched. Keep the single antialiased path.
- Palette and layout code must stay JVM-safe (no `android.graphics.Color` calls),
  because the field's layout tests use `GradePalettes` directly.
