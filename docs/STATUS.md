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
| 9 | File Explorer / file activity | Folder navigation classifier and Windows Shell activity source implemented. Windows-CI verified. File-open detection depends on Recent Items plus matching window title; close is inferred from two missing snapshots. Not universal and not yet verified on the user's desktop. |
| 10 | Excavation, fossils, collection | Pending |
| 11 | Evolution and rewards | Evolution thresholds and shared egg/cracking/hatching/baby/young/adult visuals implemented and auto-tested. Reward integration pending. |
| 12 | Dashboard statistics and settings | Basic privacy settings UI implemented (pause, Private Mode, file/folder/browser toggles, browser token). Excavation, Collection and Activity pages remain placeholders; exclusions editor and delete-history controls pending. |
| 13 | Full testing, privacy, performance | Privacy model/store and persistence rules implemented. Pause, Private Mode, app exclusions, folder exclusions and source toggles are applied in tracking paths. Settings coverage and real-device privacy/performance verification remain. |
| 14 | EXE / ZIP packaging, GitHub release | Pending |

## Latest automated validation

Windows GitHub Actions run **#16** passed:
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
