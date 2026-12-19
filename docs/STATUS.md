# DinoDig status

Legend: **Implemented** = code exists. **Auto-tested** = unit tests pass (Linux harness, plain JUnit).
**Windows-verified** = run on a real Windows 11 desktop. Nothing below is Windows-verified yet.
**Published** = in a GitHub release.

| # | Roadmap stage | State |
|---|---|---|
| 1 | Active-time counter | Implemented, auto-tested |
| 2 | Windows activity detection | Implemented (JNA). Needs Windows-verification on each build |
| 3 | Application-switch detection | Implemented, auto-tested |
| 4 | Combined tracking engine | Implemented, auto-tested |
| 5 | SQLite persistence | Implemented, auto-tested |
| 6 | Tracking-to-database integration | Implemented, auto-tested |
| 7 | Tracking connected to JavaFX | Implemented, needs Windows-verification |
| 8 | Dinosaur reactions and animations | **Reaction engine implemented + auto-tested** (priorities, cooldowns, duplicate filter, burst limit, idle/sleep/wake). **Companion animation rendering not yet wired to it.** |
| 9 | File Explorer / file activity | Folder navigation classifier implemented + auto-tested. **Windows detectors (Explorer folder, file open/close) not written yet** |
| 10 | Excavation, fossils, collection | Pending |
| 11 | Evolution and rewards | Engine auto-tested. Artwork for all stages and reward integration pending |
| 12 | Dashboard statistics and settings | Partial. Excavation, Collection, Activity, Settings pages are placeholders |
| 13 | Full testing, privacy, performance | Privacy model + store implemented, auto-tested. UI controls and DB wiring pending |
| 14 | EXE / ZIP packaging, GitHub release | Pending |

## Browser extension
Chrome/Edge Manifest V3 extension: implemented. 3 Node tests pass (never sends URL/title, honours
disable/no-token). Java loopback bridge (127.0.0.1, secret token, rejects web-page origins, no CORS):
implemented + auto-tested. Not yet loaded into a real browser.

## Honest limits
- A filesystem watcher cannot see file reads. File open will be detected via the Windows Recent
  items list (shell-opened files only); file close is inferred from the file's window closing.
  Files opened by other means will not be noticed.
- Browser tabs are not a hierarchy. Only a real browser-reported "opened from" link and tab-group
  membership are modelled.
