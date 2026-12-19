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
| 8 | Dinosaur reactions and animations | **Integrated + auto-tested:** dashboard and floating companion now share one evolution-aware renderer and reaction state; supported application switches trigger gestures; idle/sit/sleep/wake state is rendered in both views. File/folder/browser reaction sources are not yet all connected. |
| 9 | File Explorer / file activity | Folder navigation classifier implemented + auto-tested. **Windows Explorer event detector and reliable file open/close detection remain pending.** |
| 10 | Excavation, fossils, collection | Pending |
| 11 | Evolution and rewards | Engine auto-tested; egg, cracking, hatching, baby, young and adult artwork now share one renderer. Reward integration pending |
| 12 | Dashboard statistics and settings | Partial. Excavation, Collection, Activity, Settings pages are placeholders |
| 13 | Full testing, privacy, performance | Privacy model + store implemented and auto-tested; active-time/event persistence honours pause, Private Mode and app exclusions. Settings UI, folder exclusions wiring and delete-history controls pending |
| 14 | EXE / ZIP packaging, GitHub release | Pending |

## Browser extension
Chrome/Edge Manifest V3 extension: implemented. 3 Node tests are in CI (never sends URL/title, honours
disable/no-token). A Windows CI test portability issue was fixed; latest run is pending. Java loopback bridge (127.0.0.1, secret token, rejects web-page origins, no CORS):
implemented + auto-tested. Not yet loaded into a real browser.

## Honest limits
- A filesystem watcher cannot see file reads. File open will be detected via the Windows Recent
  items list (shell-opened files only); file close is inferred from the file's window closing.
  Files opened by other means will not be noticed.
- Browser tabs are not a hierarchy. Only a real browser-reported "opened from" link and tab-group
  membership are modelled.
