# DinoDig status

Legend: **Implemented** = code exists. **Auto-tested** = automated tests pass.
**Windows-CI verified** = tests/build passed on GitHub's Windows runner.
**Windows-verified** = exercised on a real Windows 11 desktop by the user.
**Published** = included in a GitHub release.

| # | Roadmap stage | State |
|---|---|---|
| 1 | Active-time counter | Implemented, auto-tested |
| 2 | Windows activity detection | JNA idle/foreground sampling implemented; Windows-CI verified. Real desktop verification still required. |
| 3 | Application-switch detection | Implemented, auto-tested |
| 4 | Combined tracking engine | Implemented, auto-tested |
| 5 | SQLite persistence | Implemented, auto-tested |
| 6 | Tracking-to-database integration | Implemented, auto-tested |
| 7 | Tracking connected to JavaFX | Implemented; Windows-CI verified for compilation/tests, real desktop verification pending |
| 8 | Dinosaur reactions and animations | Dashboard and floating companion share one evolution-aware renderer. App-switch/idle reactions integrated. File, folder and browser event pipelines are now connected; real-world reaction tuning pending. |
| 9 | File Explorer / file activity | Folder navigation classifier and Windows Shell activity source implemented. File-open remains best-effort via Recent Items and visible window-title matching; close is inferred from two missing snapshots. Candidate/session expiry and excluded-process cleanup are tested. Real desktop verification remains required. |
| 10 | Excavation, fossils, collection | Persistent four-layer dig site, activity-gated layer unlocks, one-time tiles, fossil reveals gated by both points and completed layers, reveal feedback and persistent collection. Stage F Windows CI passed. |
| 11 | Evolution and rewards | Genuine active-time evolution thresholds and shared dinosaur visuals remain unchanged. Persistent achievements now track active-time milestones, excavation layers and fossil collection; Stage F Windows CI pending. |
| 12 | Dashboard statistics and settings | Excavation, Collection and Activity pages now display live persisted data. Settings include pause/private mode/source toggles, app/folder exclusions, browser key and confirmation-gated local history/game deletion. Windows UI verification pending. |
| 13 | Full testing, privacy, performance | Central source filtering honors source toggles; event labels contain no raw paths or titles. File candidate/session bounds, stale expiry and excluded-process cleanup have regression tests. Full Windows CI and real-device privacy/performance verification still required. |
| 14 | EXE / ZIP packaging, GitHub release | Windows app-image and portable ZIP workflow passed on Stage E; public release and real Windows desktop verification remain pending. |

## Stage F work in progress

Stage F adds fossil reveals that require both earned activity points and completed excavation layers, persistent achievements for digging/collection/evolution milestones, and small reveal animations. The active-time evolution thresholds are unchanged. Windows CI is required before merging this stage.

## Latest automated validation

The Stage C Windows GitHub Actions run **#16** passed:
- Java: **78 tests, 0 failures, 0 errors, 0 skipped**.
- Chrome/Edge extension: **3 Node tests passed**.
- Windows runner: Java 21, Node 22.
- This is CI validation, not a claim of testing on the user's own desktop.

## Browser extension

Chrome/Edge Manifest V3 extension sends structural tab events only; it does not send URLs or page titles. The Java bridge binds to 127.0.0.1, requires a local secret token, rejects normal web-page origins and emits no CORS headers. Browser tracking is off by default. The extension has not yet been installed and tested in a real browser profile.

## Honest technical limits

- A filesystem watcher cannot see file reads. The current Windows file-open signal uses the Recent Items list and a matching visible window title. It can miss files opened by other means and can produce imperfect matches.
- File close is inferred from a previously matched window no longer appearing in two complete snapshots. It is not a guaranteed close notification.
- Explorer folder navigation is sampled through Windows Shell COM. It should be checked on a real Windows desktop, including multiple Explorer windows and rapid navigation.
- Browser tabs are not a hierarchy. DinoDig models browser-reported opener relationships and tab-group membership as separate relationships.
- Tracking runs while DinoDig is open. No background service/start-at-login component currently tracks activity while the app is closed.
- Raw paths and window titles are transient inputs to the detector; emitted activity events contain only short labels. Do not add raw paths, URLs, page titles, screenshots or keystroke contents to persisted history.
