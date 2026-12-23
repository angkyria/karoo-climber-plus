# Climber+

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
![Karoo 2](https://img.shields.io/badge/Karoo%202-supported-green)
![Karoo 3](https://img.shields.io/badge/Karoo%203-supported-green)

A free, open-source climb overlay for [Hammerhead Karoo](https://www.hammerhead.io)
cycling computers. Like the built-in Karoo OS Climber — but more flexible: a
floating overlay that lives on top of any ride page, with configurable palettes,
display modes, preview windows and data fields.

Built on the official [karoo-ext](https://github.com/hammerheadnav/karoo-ext)
extension API. No system modification.

| Chip (climbing) | Drawer (approaching) | Drawer (climbing) | Climbs list | Full screen |
|---|---|---|---|---|
| ![](docs/img/chip-climb.png) | ![](docs/img/drawer-approach.png) | ![](docs/img/drawer-climbing.png) | ![](docs/img/climb-list.png) | ![](docs/img/full-view.png) |

## What's different from the native Climber

Climber+ mirrors the native look — Hammerhead's own icon glyphs and the
Karoo's IBM Plex Sans Condensed font — but goes further where it counts:

- **Display modes.** Tap the profile to cycle views: the full climb with the
  completed part shaded, the remaining part only, or zoomed preview windows
  (next 2 / 5 / 10 km, configurable). Zoomed views fit their height to the
  stretch you're looking at. The native Climber has a single fixed view.
- **Grade tiles that scroll with the road.** Each tile is a fixed 100 m of the
  climb, in the same colors as the profile. The row slides left as you ride, so
  you see a steep piece coming closer; its number never changes on the way.
  Native chunks jump by a whole tile at each border.
- **Floating overlay.** Lives on top of any ride page (position, height and
  opacity are configurable) instead of being its own page.
- Plus: 6 grade palettes, configurable data fields, configurable trigger
  distance, a climbs list, and a demo mode.

## Features

- **Permanent chip** while a route is loaded:
  - `2/5 climbs` — completed / total on route
  - `IN 400` — countdown to the next climb
  - `8% ⇢ 1.4` — live grade and distance to top while climbing (with the
    Hammerhead route-to glyph in between)
- **Climb drawer** pops up automatically before each climb (configurable trigger
  distance, default 500 m):
  - elevation profile of the climb, colored by grade in 100 m chunks
  - approach progress bar: the background fills as you close in on the start
  - distance to top and elevation to top, marked with the native Hammerhead
    glyphs instead of unit labels
  - **next-500 m strip**: the 100 m tiles ahead of you with their grades, with
    the matching section highlighted on the profile — sliding smoothly as you
    ride. A tile at the edge drops its number when it gets too narrow
- **Full-screen view** (swipe up): profile + four **configurable data fields** —
  the overlay's own climb metrics (among them the average grade left to the top
  and the steepest 100 m still ahead), plus *anything the Karoo provides*: every
  karoo-ext data stream (power, heart rate, VAM, laps, live segments, e-bike,
  and so on) selectable from a categorized picker. With
  [Ki2](https://github.com/valterc/ki2) installed, Shimano Di2 fields are
  available too (gears, gear ratio, shift counts, Di2 battery)
- **Climbs list**: the next 3 climbs in the drawer, the full scrollable list in
  full screen — to start / length / avg grade, rows colored by grade, finished
  climbs ticked off with a checkmark
- **Display modes**, cycled by tapping the profile:
  - full climb (completed part shaded)
  - remaining part only
  - preview windows: next 2 / 5 / 10 km (customizable list; windows longer than
    the remaining climb are skipped, auto-reverts when you pass them)
- **6 grade palettes**: Karoo, Wahoo, Garmin, Zwift, HSLuv, Turbo
  (adapted from [Barberfish](https://github.com/jpweytjens/barberfish))
- Metric and imperial units (follows your Karoo rider profile)
- Overlay position (top/bottom), height and opacity settings
- **Demo mode**: preview everything on the couch, no route or ride needed
- **Elevation history data field**: a graphical Karoo data field showing the
  elevation you've ridden so far on this ride, refitting to the whole ride as
  it grows and colored by grade with the selected palette. Each pixel column
  shows the steepest 100 m chunk it covers, so short ramps stay visible on long
  rides. Current elevation and ascent sit on top, with min/max labels and a
  distance grid when the field is big enough. Works with or without a route
- **Shares the screen with [Workout+](https://github.com/angkyria/karoo-workout-plus)**
  (0.1.8): with both apps running, the two bottom chips sit side by side
  (Climber+ left, Workout+ right) instead of overlapping, and a chip steps
  aside while the other app's drawer or full page is open. When both want a
  drawer or full page, the *Overlay priority* setting in Workout+ picks which
  one stays

### Gestures

Swipe directions follow the overlay position: swiping away from the anchored
edge grows the panel, swiping toward it shrinks.

| Action | Gesture (top) | Gesture (bottom) |
|---|---|---|
| Open the drawer | tap chip | tap chip |
| Cycle display modes | tap drawer/full profile | tap drawer/full profile |
| Grow: drawer → full screen | swipe down | swipe up |
| Shrink: full screen → drawer → chip | swipe up | swipe down |
| Scroll climbs (full-screen list) | drag | drag |

The **bottom-left hardware button** also shrinks the panel one step while the
drawer or full screen is open (same as the shrink swipe). In chip mode all
hardware buttons keep their native Karoo actions.

## Installation

Climber+ works on Karoo 2 and Karoo 3 (Karoo OS with Extensions support).

**Via the Hammerhead companion app** (Karoo 3, recommended): open
[the latest APK link](../../releases/latest/download/karoo-climber-plus.apk)
on your phone and share it with the Hammerhead Companion app to sideload it.
Once installed, the Karoo picks up new releases automatically (the app
publishes a karoo-ext `manifest.json` with each release).

**Via adb:**

1. Download the latest `karoo-climber-plus.apk` from the
   [releases page](../../releases) (or build it, see below).
2. Enable Developer Options + USB debugging on the Karoo
   ([Hammerhead guide](https://support.hammerhead.io/hc/en-us/articles/30696553134363)).
3. Install:
   ```sh
   adb install karoo-climber-plus.apk
   ```

Then open **Climber+** from the Karoo launcher and grant the
**draw over other apps** permission (required for the overlay window).
Optional: flip on **Demo mode** in the settings to see the overlay in action
immediately.

On a ride: load a route with detected climbs and start navigating — the chip
appears right away, the drawer pops before each climb.

## Configuration

Open the Climber+ app on the Karoo:

- **Overlay**: enable/disable, permission status
- **Gradient palette**: 6 palettes with preview strips
- **Base display mode**: full climb / remaining only / both (in the tap cycle)
- **Show before climb**: 100–2000 m trigger distance
- **Tap preview windows**: add/remove custom km windows
- **Position / Height / Opacity**: where and how big the drawer is
- **Full-screen view fields**: pick the four data fields from a categorized
  menu — climb metrics, any Karoo data stream, and Ki2 (Di2) fields
- **Debug**: demo mode with a canned two-climb route
- **Elevation history field**: in Karoo's page editor, add *Elevation history*
  from the Climber+ category to any ride page. It uses the palette chosen here
  and records only while it's on a page of the active ride profile

## Building

Requires JDK 17 and the Android SDK (platform 34). `karoo-ext` resolves via
JitPack — no GitHub credentials needed.

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/karoo-climber-plus-debug.apk
./gradlew testDebugUnitTest    # unit tests (climb math, modes, polyline codec)
```

Release builds are signed with a local keystore: copy `keystore.properties`
(see `app/build.gradle.kts`; not committed) pointing at your own keystore,
then `./gradlew assembleRelease` produces
`app/build/outputs/apk/release/karoo-climber-plus.apk`.

### Releasing

Releases are cut by CI (`.github/workflows/release.yml`): bump `versionCode`
and `versionName` in `app/build.gradle.kts`, then tag and push:

```sh
git tag v0.2.0 && git push origin v0.2.0
```

The workflow runs the unit tests, builds the signed APK and publishes a GitHub
release with `karoo-climber-plus.apk` and the karoo-ext `manifest.json`
attached (installed devices see the update automatically). Signing uses the
repo secrets `KEYSTORE_BASE64` (`base64 -i` of the `.jks`),
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## How it works

- Route, climbs and the elevation profile come from karoo-ext
  `OnNavigationState` — the same climb data Karoo's own Climber uses.
- Rider progress is derived from the `DISTANCE_TO_DESTINATION` stream.
- The overlay is a standard Android `TYPE_APPLICATION_OVERLAY` window (the
  same approach as [Ki2](https://github.com/valterc/ki2)) hosted by the
  extension's foreground service.
- Rendering is a plain `Canvas` view with per-climb caching — cheap enough for
  the Karoo 2.
- The elevation history records the `DISTANCE` and barometric elevation
  (`PRESSURE_ELEVATION_CORRECTION`) streams while the field is placed, smooths
  them over ±25 m and grades fixed 100 m chunks. It's drawn into a bitmap and
  sent through karoo-ext's `RemoteViews` at most every 5 s.

### Limitations

- While Karoo reroutes you, climbs are counted along the new way and drawn as a
  plain slope (Karoo gives no elevation for it); the real profile returns when
  you rejoin. Off the route without a way back, the overlay hides until then.
- If Karoo OS doesn't provide an elevation polyline for a route, the profile
  falls back to a constant-grade rendering from the climb summary.
- System data fields show `--` until their stream produces values (in-ride).
- Ki2 (Di2) fields need the [Ki2](https://github.com/valterc/ki2) extension
  installed and the shifters paired/awake.
- The elevation history starts over if the extension restarts mid-ride.

## Credits

- [karoo-ext](https://github.com/hammerheadnav/karoo-ext) by Hammerhead
  (Apache-2.0)
- Grade palettes adapted from
  [Barberfish](https://github.com/jpweytjens/barberfish) (Apache-2.0)
- Overlay window pattern inspired by [Ki2](https://github.com/valterc/ki2)
  by valterc
- More Karoo extensions: [awesome-karoo](https://github.com/timklge/awesome-karoo)

## Disclaimer

This app is not affiliated with, endorsed by, or supported by Hammerhead or
SRAM. Use at your own risk; keep your eyes on the road.

## License

[Apache License 2.0](LICENSE) — Copyright 2026 hazzus
