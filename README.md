<div align="center">

# 🦖 DinoDig

### Your tiny desktop dinosaur. Your everyday adventures. Your own fossil collection.

A lightweight Windows companion that notices supported computer activity, reacts with personality, grows through genuine active use, and turns exploration into a little excavation game.

[![Windows](https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4?logo=windows&logoColor=white)](https://www.microsoft.com/windows)
[![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)](https://www.java.com/)
[![JavaFX](https://img.shields.io/badge/JavaFX-21.0.5-2C8EBB)](https://openjfx.io/)
[![License](https://img.shields.io/badge/License-See%20repository-lightgrey)](LICENSE)

<br/>

<a href="https://github.com/AnirudhSingh1245/DinoDig/actions/runs/50575278474">
  <img src="https://img.shields.io/badge/⬇%20DOWNLOAD-DinoDig%20for%20Windows-238636?style=for-the-badge&logo=windows&logoColor=white" alt="Download DinoDig for Windows"/>
</a>

<br/>

**Windows build artifact:** contains `DinoDig.exe` and its runtime files. This temporary Actions artifact expires on 19 January 2027; a permanent GitHub Release is not published yet.

[View all releases](https://github.com/AnirudhSingh1245/DinoDig/releases) · [Report a bug](https://github.com/AnirudhSingh1245/DinoDig/issues) · [Explore the source](https://github.com/AnirudhSingh1245/DinoDig)

</div>

---

## 🌱 What is DinoDig?

DinoDig is a small desktop dinosaur companion designed to make ordinary computer use feel a little more alive. It can react to supported app, file, folder and browser-tab events, while your genuine active time helps your dinosaur evolve. Your exploration also earns excavation points that you can use to uncover fossils.

It is an evolving project. Some activity detection is best-effort, and browser integration needs to be enabled and configured by you.

## ✨ Features

| Feature | What it does |
|---|---|
| 🦕 Desktop companion | A floating dinosaur and dashboard share the same evolving character. |
| 💚 Reactions | Short reactions to supported app, file, folder and browser-tab activity. |
| 🌿 Evolution | Active-time progress persists across sessions while DinoDig is running. |
| 🧭 Exploration | Folder navigation and browser-tab relationships can trigger exploration reactions. |
| ⛏️ Excavation | Earn activity points, dig through four layers and reveal fossils. |
| 🏆 Collection | Keep achievements for digging, fossil discoveries and evolution milestones. |
| 🔒 Privacy controls | Pause tracking, use Private Mode, choose sources and exclude apps or folders. |
| 💾 Local data | Activity and game data are stored locally in SQLite. |

## 🦴 Explore, dig and collect

- Explore supported computer activity to earn points.
- Dig through a persistent **3 × 3** soil grid across **four layers**.
- Each patch can be cleared once per layer.
- Deeper layers unlock through normal activity progression.
- Fossils require both the point threshold and the required completed layer.
- Collect achievements as you progress.

Repeated events are limited by cooldowns and a daily point cap. Clicking the digging grid repeatedly does not generate activity points.

## 🐣 Your dinosaur grows with active time

DinoDig tracks genuine active time while the app is running. Progress is saved across sessions; paused or idle time is not backfilled. Evolution is separate from short-term reactions.

> **Important:** DinoDig does not currently monitor activity while the application is closed.

## 🔐 Privacy comes first

- Tracking sources start **disabled**. You choose what to enable.
- Pause tracking whenever you want.
- Private Mode stops event history, reactions and game progression while preserving the active-time total.
- Enable file, folder and browser sources independently.
- Exclude applications and folders.
- Delete local activity history and game progress from Settings.
- Browser integration sends structural tab-event metadata to the local DinoDig bridge; it does not need page URLs, titles, page contents, history or cookies.

DinoDig does not require screenshots, keystroke contents or file contents. File-open/close detection is inferred on a best-effort basis from Windows Recent Items and matching visible window titles; these raw values are not written to the activity timeline.

## ⬇️ Install on Windows

1. Click the **Download DinoDig for Windows** button at the top of this page. It opens the GitHub Actions build page; sign in to GitHub and download the `DinoDig-Windows-x64` artifact.
2. Extract the downloaded ZIP.
3. Open the extracted `DinoDig` folder.
4. Double-click **`DinoDig.exe`**.

The package includes its application runtime files. You do not need to install Java separately.

If Windows SmartScreen displays a warning, verify that you downloaded the ZIP from this repository's official [Releases page](https://github.com/AnirudhSingh1245/DinoDig/releases). Only run software you trust.

## 🌐 Browser companion setup

Browser tracking is optional and disabled by default.

1. Start DinoDig.
2. Open **Settings** and explicitly enable browser tracking.
3. Copy the local connection key shown by DinoDig. Keep it private.
4. In Chrome or Edge, open the browser's Extensions page and turn on **Developer mode**.
5. Select **Load unpacked** and choose the `browser-extension` folder from the source repository.
6. Open the extension options and enter the local connection key.

The bridge listens on loopback (`127.0.0.1`) and requires the local key. The extension is designed to send tab-event metadata only. Firefox has a separate manifest variant (`manifest.firefox.json`); browser-specific compatibility still needs real-world verification.

## 🛠️ Run from source

### Requirements

- Windows 10 or 11
- JDK 21
- Maven 3.9+
- Node.js 22 (for browser-extension tests)

### Launch

```powershell
mvn javafx:run
```

### Test

```powershell
mvn --batch-mode clean test
node --test "browser-extension/test/*.test.js"
```

## 📁 Local data

On Windows, DinoDig stores its database, privacy settings and browser connection key under:

```text
%LOCALAPPDATA%\\DinoDig
```

Your local browser connection key is private. Never post it in an issue, screenshot or public log.

## ⚠️ Current limitations

- Activity tracking runs only while DinoDig is open; there is no background tracking service when it is closed.
- Windows Explorer folder detection is sampled and can miss rapid navigation or unusual Explorer configurations.
- File-open detection is best-effort; some applications do not create Recent Items entries or expose a matching window title. File-close is inferred from disappearing windows.
- Browser tracking requires the companion extension and explicit opt-in in DinoDig Settings.
- Browser tabs are represented through opener and tab-group relationships, not as a literal folder tree.
- Automated Windows packaging checks verify the launcher and runtime layout, but they cannot replace testing on a range of real Windows PCs and browser profiles.

## 🧪 Project status

DinoDig is an actively evolving beta. Please report reproducible bugs through [GitHub Issues](https://github.com/AnirudhSingh1245/DinoDig/issues). Do not include passwords, browser tokens, private URLs, personal files or other sensitive information in bug reports.

See [docs/STATUS.md](docs/STATUS.md) for implementation notes, validation status and known technical limits.

---

<div align="center">

**Made with curiosity, code and a little dinosaur energy. 🦖**

[⬆ Back to top](#-dinodig)

</div>
