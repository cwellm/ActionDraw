<#
.SYNOPSIS
    Builds ActionDraw into dist\ActionDraw, ready to run from there or from anywhere it is copied to;
    installs it for you, with a Start-menu entry and a desktop shortcut; or uninstalls it.

.DESCRIPTION
    With no parameters: builds the app - no tests - and puts it, with its own Java runtime, in
    dist\ActionDraw, replacing the one there. Start it with dist\ActionDraw\ActionDraw.exe.
    Your settings, boards, concepts, sketches and collages are never touched: they live with your
    user, not beside the app.

.PARAMETER Full
    Runs the tests and the lint first; nothing is built where they fail.

.PARAMETER Install
    Builds as above, then installs the app for you alone - no admin rights - in
    %LOCALAPPDATA%\Programs\ActionDraw, with a Start-menu entry and a desktop shortcut, both
    "ActionDraw". Run again, it updates the installed app in place.

.PARAMETER Uninstall
    Removes the installed app and its two shortcuts. Builds nothing.

.EXAMPLE
    .\build.ps1
.EXAMPLE
    .\build.ps1 -Install
.EXAMPLE
    .\build.ps1 -Full -Install
.EXAMPLE
    .\build.ps1 -Uninstall
#>
param(
    [switch]$Full,
    [switch]$Install,
    [switch]$Uninstall
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$image = Join-Path $root 'app\desktop\build\compose\binaries\main\app\ActionDraw'
$dist = Join-Path $root 'dist'
$target = Join-Path $dist 'ActionDraw'

# Where it is installed: for the user alone, as Windows keeps such programs.
$installed = Join-Path $env:LOCALAPPDATA 'Programs\ActionDraw'
$startMenu = Join-Path ([Environment]::GetFolderPath('Programs')) 'ActionDraw.lnk'
$desktop = Join-Path ([Environment]::GetFolderPath('Desktop')) 'ActionDraw.lnk'

function Fail([string]$message, [string]$what = 'Not built') {
    Write-Host ''
    Write-Host "${what}: $message" -ForegroundColor Red
    exit 1
}

function Step([string]$message) {
    Write-Host ''
    Write-Host "== $message" -ForegroundColor Cyan
}

# [folder] replaced by [from], or - without [from] - taken away. Moved aside first: that fails
# whole while anything in it is in use, where deleting would leave half of it behind. False when it
# is in use.
function Replace([string]$folder, [string]$from) {
    $old = "$folder.old"
    if (Test-Path $old) { Remove-Item -Recurse -Force $old }
    if (Test-Path $folder) {
        try {
            Rename-Item $folder (Split-Path $old -Leaf)
        } catch {
            return $false
        }
    }
    if ($from) {
        New-Item -ItemType Directory -Force (Split-Path $folder) | Out-Null
        Copy-Item -Recurse $from $folder
    }
    if (Test-Path $old) { Remove-Item -Recurse -Force $old }
    return $true
}

$keptNote = "Your settings ($(Join-Path $HOME '.actiondraw')) and your boards, concepts, sketches and collages are where they were."

if ($Install -and $Uninstall) { Fail 'choose -Install or -Uninstall, not both.' 'Nothing done' }

if ($Uninstall) {
    Step 'Uninstalling'
    $was = Test-Path $installed
    if (-not (Replace $installed $null)) {
        Fail "ActionDraw is running from $installed - close it and uninstall again." 'Not uninstalled'
    }
    $links = @($startMenu, $desktop) | Where-Object { Test-Path $_ }
    $links | ForEach-Object { Remove-Item -Force $_ }
    Write-Host ''
    if ($was -or $links) {
        Write-Host 'ActionDraw is uninstalled: the app and its Start-menu entry and desktop shortcut are gone.' -ForegroundColor Green
    } else {
        Write-Host 'ActionDraw was not installed - nothing to take away.' -ForegroundColor Green
    }
    Write-Host $keptNote
    exit 0
}

# A JDK 17 or newer, with jpackage: Gradle runs on it, and it packs the app with its own runtime.
$javaHome = $env:JAVA_HOME
if (-not $javaHome) {
    $onPath = Get-Command java -ErrorAction SilentlyContinue
    if ($onPath) { $javaHome = Split-Path (Split-Path $onPath.Source) }
}
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome 'bin\java.exe'))) {
    Fail 'no Java found. Install a JDK 17 (for example Temurin 17, adoptium.net) and set JAVA_HOME to it.'
}
$versionLine = (& cmd /c "`"$(Join-Path $javaHome 'bin\java.exe')`" -version 2>&1" | Select-Object -First 1) -as [string]
$major = if ($versionLine -match 'version "(1\.)?(\d+)') { [int]$Matches[2] } else { 0 }
if ($major -lt 17) {
    Fail "the Java at $javaHome is $versionLine - a JDK 17 or newer is needed (for example Temurin 17). Set JAVA_HOME to it."
}
if (-not (Test-Path (Join-Path $javaHome 'bin\jpackage.exe'))) {
    Fail "the Java at $javaHome has no jpackage: it is a runtime, not a JDK. Install a JDK 17 and set JAVA_HOME to it."
}
$env:JAVA_HOME = $javaHome

Push-Location $root
try {
    if ($Full) {
        Step 'Tests and lint (-Full)'
        & .\gradlew.bat test ktlintCheck
        if ($LASTEXITCODE -ne 0) { Fail 'the tests or the lint failed - see Gradle''s report above.' }
    }

    Step 'Building the app'
    & .\gradlew.bat :app:desktop:createDistributable
    if ($LASTEXITCODE -ne 0) { Fail 'Gradle failed - see its message above.' }
    if (-not (Test-Path (Join-Path $image 'ActionDraw.exe'))) { Fail "Gradle finished, but there is no app in $image." }

    Step 'Into dist'
    if (-not (Replace $target $image)) {
        Fail "$target could not be replaced - is ActionDraw running from there? Close it and build again."
    }
} finally {
    Pop-Location
}

$bytes = (Get-ChildItem -Recurse -File $target | Measure-Object -Property Length -Sum).Sum
Write-Host ''
Write-Host ("ActionDraw is in {0} ({1:N0} MB)." -f $target, ($bytes / 1MB)) -ForegroundColor Green

if (-not $Install) {
    Write-Host "Start it with $(Join-Path $target 'ActionDraw.exe') - or copy the folder anywhere and start it there."
    exit 0
}

Step 'Installing'
if (-not (Replace $installed $target)) {
    Fail "ActionDraw is running from $installed - close it and install again." 'Built, but not installed'
}
$exe = Join-Path $installed 'ActionDraw.exe'
$shell = New-Object -ComObject WScript.Shell
foreach ($link in @($startMenu, $desktop)) {
    $shortcut = $shell.CreateShortcut($link)
    $shortcut.TargetPath = $exe
    $shortcut.WorkingDirectory = $installed
    $shortcut.IconLocation = "$exe,0"
    $shortcut.Description = 'ActionDraw - drawing practice, boards, concepts, sketches, collages'
    $shortcut.Save()
}
Write-Host ''
Write-Host "ActionDraw is installed in $installed." -ForegroundColor Green
Write-Host 'Start it from the Start menu or the desktop: ActionDraw. Build with -Install again to update it; -Uninstall takes it away.'
Write-Host $keptNote
