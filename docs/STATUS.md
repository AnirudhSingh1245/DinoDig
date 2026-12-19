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
| 5 | SQLite persistence | Implemented and auto-tested, including database reopening. |
| 6 | Tracking-to-database integration | Implemented and auto-tested, including pause accounting and delete-baseline coverage. |
| 7 | Tracking connected to JavaFX | Implemented; Windows-CI verified for compilation/tests, real desktop verification pending. |
| 8 | Dinosaur reactions and animations | Shared evolution-aware renderer; app-switch/idle reactions integrated. File, folder and browser event pipelines connected; real-world reaction tuning pending. |
| 9 | File Explorer / file activity | Folder navigation classifier and Windows Shell source implemented. Explorer sessions are isolated per window, bounded and expired. File-open remains best-effort via Recent Items and visible window-title matching; close is inferred from two missing snapshots. Real desktop verification required. |
| 10 | Excavation, fossils, collection | Persistent four-layer dig site, activity-gated layer unlocks, one-time tiles, fossil reveals gated by points and completed layers, reveal feedback and persistent collection. |
| 11 | Evolution and rewards | Genuine active-time evolution thresholds and shared dinosaur visuals; persistent achievements for active-time, excavation and fossil milestones. |
| 12 | Dashboard statistics and settings | Excavation, Collection and Activity pages display persisted data. Settings include pause/private mode/source toggles, app/folder exclusions, browser key and confirmation-gated local history/game deletion. Windows UI verification pending. |
| 13 | Full testing, privacy, performance | Regression coverage includes source toggles, pause/private mode, app/folder exclusions, settings persistence, browser bridge auth/origin/loopback checks, per-Explorer-window state and bounded file sessions. Real-device privacy/performance verification required. |
| 14 | EXE / ZIP packaging, GitHub release | Windows app-image and portable ZIP workflows passed on the Stage I PR head. Latest-main rebuild after Stage I merge is running; public release and real Windows desktop verification remain pending. |

## Latest verified checks

- Stage G merged to main; Windows CI and packaging passed on its main commit.
- Stage H PR #7 merged to main after both Windows CI and Windows packaging passed on the exact PR head. Windows CI reported 94 Java tests with zero failures; the package workflow uploaded the Windows x64 artifact.
- Stage H added per-Explorer-window navigation sessions, inactivity expiry, a 32-window bound and Recent Items cache pruning.
- Main-branch Windows CI and packaging were triggered again after the Stage H merge. Verify those latest-main runs before release.
- Stage I PR #8 is merged to main. Windows CI passed with 97 Java tests and zero failures; browser extension tests passed. The Windows app-image and portable ZIP workflow also passed on the Stage I PR head.
- Stage I adds independent source-toggle coverage, Private Mode active-time/event-history coverage and deletion-baseline coverage.
- Stage J closes the local browser bridge during application shutdown; its Windows CI and packaging checks are pending.

## Browser extension

Chrome/Edge Manifest V3 extension sends structural tab events only; it does not send URLs or page titles. The Java bridge binds to 127.0.0.1, requires a local secret token, rejects normal web-page origins and sends no CORS headers. Browser tracking is off by default. Automated bridge tests cover authentication, invalid tokens, rejected origins, disabled tracking, malformed payloads and loopback binding. The extension has not yet been installed and tested in a real browser profile.

## Honest technical limits

- A filesystem watcher cannot see file reads. The current Windows file-open signal uses the Recent Items list and a matching visible window title. It can miss files opened by other means and can produce imperfect matches.
- File close is inferred from a previously matched document window no longer appearing in two complete snapshots. It is not a guaranteed close notification.
- Explorer folder navigation is sampled through Windows Shell COM. It can miss rapid navigation or unusual Explorer configurations; per-window session isolation reduces false navigation events when multiple Explorer windows are open.
- Recent Items cache is limited to shortcuts modified within five minutes and is pruned as items leave that window.
- Browser tabs are modelled through browser-reported opener relationships and tab-group membership; they are not treated as a real folder tree.
- Tracking runs only while DinoDig is open. No background service/start-at-login component currently tracks activity while the app is closed.
- Raw paths and window titles are transient inputs to the detector; emitted activity events contain only short labels. Do not add raw paths, URLs, page titles, screenshots or keystroke contents to persisted history.
