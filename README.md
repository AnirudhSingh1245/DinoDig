# DinoDig

A lightweight Windows desktop dinosaur companion that reacts to supported computer activity and turns natural exploration into a small fossil-excavation game.

> **Development status:** Active development. The project is not yet a finished public release. Windows CI is used for automated validation; real Windows desktop verification is still required.

## Current features

- Floating dinosaur companion and dashboard share the same evolution-aware character renderer.
- Active-time progression accumulates across sessions while DinoDig is running. Paused time is not backfilled.
- Short reactions for supported app, folder, file and browser events.
- Explorer folder-navigation classification through Windows Shell sampling.
- Best-effort file-open/close inference using Windows Recent Items and matching visible window titles. This is not universal file-system open/close detection.
- Optional Chrome/Edge Manifest V3 extension and localhost bridge. Browser tracking is off by default.
- Activity-driven excavation points with per-event cooldowns and a daily cap.
- Persistent 3×3 soil grids, four excavation layers, and fossil reveals that require both activity points and completed digging.
- Persistent achievements for first dig, completed layers, fossil collection and genuine active-time evolution milestones.
- Local SQLite storage and privacy settings.

## Excavation gameplay

Supported exploration events earn points. Repeated events are limited by cooldowns, and points are capped per day. Fossils unlock at progression thresholds.

The Excavation page contains a 3×3 grid across four layers. Each soil patch can be cleared once per layer; cleared patches and completed layers persist locally. Digging itself does not award points, so repeatedly clicking the grid cannot be used to farm progression. Deeper layers unlock through normal supported activity. Fossils are revealed only when both their point threshold and required completed layer are reached. The Collection page also records persistent achievements for excavation, fossil discoveries and active-time evolution milestones.

## Privacy controls

- Pause tracking to stop active-time counting and event collection.
- Private Mode keeps the active-time total but stops event history, reactions and game progression.
- Enable or disable file, folder and browser sources independently.
- Exclude applications and folders.
- Delete local activity history and game progress from Settings.

DinoDig does not need screenshots, keystroke contents, file contents, browser URLs or page titles. The Windows file detector uses transient Recent Items targets and window titles for best-effort matching; those raw values are not written to the activity timeline.

## Important limitations

- Activity tracking currently runs only while DinoDig is open. It does not monitor the computer in the background while the app is closed.
- Windows Explorer folder detection is sampled and may miss rapid navigation or unusual Explorer configurations.
- File-open detection is best-effort and may miss files opened by applications that do not create Recent Items entries or expose a matching window title. File-close is inferred from disappearing windows.
- Browser tracking requires loading the extension and enabling it in DinoDig Settings.
- Browser tabs are modelled through opener and tab-group relationships; they are not treated as a real folder tree.

## Run from source

Requirements:
- Windows 10/11
- JDK 21
- Maven 3.9+
- Node.js 22 (for browser-extension tests)

Run the desktop app:

```powershell
mvn javafx:run
```

Run automated tests:

```powershell
mvn --batch-mode clean test
node --test "browser-extension/test/*.test.js"
```

## Browser extension setup

1. Start DinoDig.
2. Open Settings and enable browser tracking.
3. Copy the local connection key shown in Settings.
4. In Chrome or Edge, open the Extensions page and enable Developer mode.
5. Choose **Load unpacked** and select the repository's `browser-extension` folder.
6. Open the extension options and paste the connection key.

The bridge listens on localhost only. Keep the key private; it authorizes the local extension connection.

## Data location

On Windows, DinoDig stores its database, privacy settings and browser connection key under:

```text
%LOCALAPPDATA%\DinoDig
```

## Project status

See [docs/STATUS.md](docs/STATUS.md) for the implementation roadmap, validation status and known technical limits.

A downloadable EXE/ZIP will be linked here after Windows packaging and real-device testing are complete.
