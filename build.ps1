<#
.SYNOPSIS
    Builds ActionDraw into dist\ActionDraw, ready to run from there or from anywhere it is copied to.

.DESCRIPTION
    With no parameters: builds the app - no tests - and puts it, with its own Java runtime, in
    dist\ActionDraw, replacing the one there. Start it with dist\ActionDraw\ActionDraw.exe.
    Your settings, boards, concepts, sketches and collages are not touched: they live with your
    user, not beside the app.

.PARAMETER Full
    Runs the tests and the lint first; nothing is built where they fail.

.EXAMPLE
    .\build.ps1
.EXAMPLE
    .\build.ps1 -Full
#>
param(
    [switch]$Full
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$image = Join-Path $root 'app\desktop\build\compose\binaries\main\app\ActionDraw'
$dist = Join-Path $root 'dist'
$target = Join-Path $dist 'ActionDraw'

function Fail([string]$message) {
    Write-Host ''
    Write-Host "Not built: $message" -ForegroundColor Red
    exit 1
}

function Step([string]$message) {
    Write-Host ''
    Write-Host "== $message" -ForegroundColor Cyan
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
    # Moved aside first: that fails whole while anything in it is in use, where deleting would
    # leave half of it behind.
    $old = Join-Path $dist 'ActionDraw.old'
    if (Test-Path $old) { Remove-Item -Recurse -Force $old }
    if (Test-Path $target) {
        try {
            Rename-Item $target 'ActionDraw.old'
        } catch {
            Fail "$target could not be replaced - is ActionDraw running from there? Close it and build again."
        }
    }
    New-Item -ItemType Directory -Force $dist | Out-Null
    Copy-Item -Recurse $image $target
    if (Test-Path $old) { Remove-Item -Recurse -Force $old }
} finally {
    Pop-Location
}

$bytes = (Get-ChildItem -Recurse -File $target | Measure-Object -Property Length -Sum).Sum
Write-Host ''
Write-Host ("ActionDraw is in {0} ({1:N0} MB)." -f $target, ($bytes / 1MB)) -ForegroundColor Green
Write-Host "Start it with $(Join-Path $target 'ActionDraw.exe') - or copy the folder anywhere and start it there."
