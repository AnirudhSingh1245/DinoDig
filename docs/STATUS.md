# DinoDig status

Legend: **Implemented** = code exists. **Auto-tested** = automated tests pass.
**Windows-CI verified** = tests/build passed on GitHub's Windows runner.
**Windows-verified** = exercised on a real Windows 11 desktop by the user.
**Published** = included in a GitHub release.

| # | Roadmap stage | State |
|---|---|---|
| 1 | Active-time counter | Implemented and auto-tested. |
| 2 | Windows activity detection | JNA idle/foreground sampling implemented; Windows-CI verified. Real desktop verification still required. |
| 3 | Application-switch detection | Implemented and auto-tested. |
| 4 | Combined tracking engine | Implemented and auto-tested. |
| 5 | SQLite persistence | Implemented and auto-tested. |
| 6 | Tracking-to-database integration | Implemented and auto-tested. |
| 7 | Tracking connected to JavaFX | Implemented; Windows-CI verified for compilation/tests, real desktop verification pending. |
| 8 | Dinosaur reactions and animations | Shared evolution-aware renderer; app-switch/idle reactions integrated. File, folder and browser event pipelines connected; real-world reaction tuning pending. |
| 9 | File Explorer / file activity | Folder navigation classifier and Windows Shell source implemented. Explorer sessions are isolated per window, bounded and expired. File-open remains best-effort via Recent Items and visible window-title matching; close is inferred from two missing snapshots. Real desktop verification required. |
| 10 | Excavation, fossils, collection | Persistent four-layer dig site, activity-gated layer unlocks, one-time tiles, fossil reveals gated by points and completed layers, reveal feedback and persistent collection. |
| 11 | Evolution and rewards | Genuine active-time evolution thresholds and shared dinosaur visuals; persistent achievements for active-time, excavation and fossil milestones. |
| 12 | Dashboard statistics and settings | Excavation, Collection and Activity pages display persisted data. Settings include pause/private mode/source toggles, app/folder exclusions, browser key and confirmation-gated local history/game deletion. Windows UI verification pending. |
| 13 | Full testing, privacy, performance | Source filtering, privacy-safe event labels, bounded file sessions and per-Explorer-window folder sessions have regression coverage. Full Windows CI and real-device privacy/performance verification required. |
| 14 | EXE / ZIP packaging, GitHub release | Windows app-image and portable ZIP workflow implemented and previously passed. Latest-main packaging must pass; public release and real Windows desktop verification remain pending. |

## Latest automated validation

The latest merged Stage G commit passed its Windows pull-request CI and Windows package workflows. The merged main-branch CI and package workflows are running again against the merge commit. Stage H adds regression coverage for independent Explorer windows, session expiry and bounded state; its branch CI will validate those changes.

## Browser extension

Chrome/Edge Manifest V3 extension sends structural tab events only; it does not send URLs or page titles. The Java bridge binds to 127.0.0.1, requires a local secret token, rejects normal web-page origins and emits no CORS headers. Browser tracking is off by default. The extension has not yet been installed and tested in a real browser profile.

## Honest technical limits

- A filesystem watcher cannot see file reads. The current Windows file-open signal uses the Recent Items list and a matching visible window title. It can miss files opened by other means and can produce imperfect matches.
- File close is inferred from a previously matched document window no longer appearing in two complete snapshots. It is not a guaranteed close notification.
- Explorer folder navigation is sampled through Windows Shell COM. It can miss rapid navigation or unusual Explorer configurations; per-window session isolation reduces false navigation events when multiple Explorer windows are open.
- Recent Items cache is limited to shortcuts modified within five minutes and is pruned as items leave that window.
- Browser tabs are modelled through browser-reported opener relationships and tab-group membership; they are not treated as a real folder tree.
- Tracking runs only while DinoDig is open. No background service/start-at-login component currently tracks activity while the app is closed.
- Raw paths and window titles are transient inputs to the detector; emitted activity events contain only short labels. Do not add raw paths, URLs, page titles, screenshots or keystroke contents to persisted history.
