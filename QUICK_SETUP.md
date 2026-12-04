# Quick setup

**Needs:** Windows 10/11 or Linux, 64-bit, and a **JDK 17** with `JAVA_HOME` set to it (for
example Temurin 17, [adoptium.net](https://adoptium.net)). Gradle comes with the repository.

## Build

In the repository's folder — Windows, PowerShell:

```powershell
.\build.ps1
```

Linux, or Git Bash on Windows:

```bash
./build.sh
```

The app lands in **`dist/ActionDraw`**, with its own Java runtime: start `ActionDraw.exe`
(Linux: `bin/ActionDraw`). The folder can be copied anywhere and started there; your settings,
boards, concepts, sketches and collages live with your user, not beside the app, so nothing is lost.

On the first start ActionDraw asks once where your things should live: one **library folder**
(with *Boards*, *Concepts*, *Sketches*, *Collages* inside), or as they are. **Your things**, in the
palette's top right corner, shows and changes it later.

## Install (Windows)

```powershell
.\build.ps1 -Install
```

Builds, then installs for you alone — no admin rights — in `%LOCALAPPDATA%\Programs\ActionDraw`,
with an **ActionDraw** entry in the Start menu and on the desktop. Run it again to update (close
the app first). `.\build.ps1 -Uninstall` takes the app and its shortcuts away — never your
settings or your work.

## Parameters

| `build.ps1` | `build.sh` | What it does |
|---|---|---|
| *(none)* | *(none)* | builds the app, without tests, into `dist/ActionDraw` |
| `-Full` | `--full` | runs the tests and the lint first — a quarter of an hour — and builds nothing if they fail |
| `-Install` | — | builds, then installs with Start-menu entry and desktop shortcut; with `-Full`, tested first |
| `-Uninstall` | — | removes the installed app and its shortcuts; builds nothing |

If PowerShell will not run the script:
`powershell -ExecutionPolicy Bypass -File .\build.ps1` (with any parameters after it).
