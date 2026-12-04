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

| Parameter | What it does |
|---|---|
| *(none)* | builds the app, without tests, into `dist/ActionDraw` |
| `-Full` (bash: `--full`) | runs the tests and the lint first — a quarter of an hour — and builds nothing if they fail |

If PowerShell will not run the script:
`powershell -ExecutionPolicy Bypass -File .\build.ps1`.
