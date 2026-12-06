#!/usr/bin/env bash
# Builds ActionDraw into dist/ActionDraw, ready to run from there or from anywhere it is copied to.
#
#   ./build.sh           the app - no tests - with its own Java runtime, in dist/ActionDraw,
#                        replacing the one there
#   ./build.sh --full    the tests and the lint first; nothing is built where they fail
#
# Your settings, boards, concepts, sketches and collages are not touched: they live with your
# user, not beside the app.
set -euo pipefail

usage() { sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'; }

full=false
for arg in "$@"; do
    case "$arg" in
        --full|-Full) full=true ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Unknown option: $arg"; echo; usage; exit 2 ;;
    esac
done

root="$(cd "$(dirname "$0")" && pwd)"
image="$root/app/desktop/build/compose/binaries/main/app/ActionDraw"
dist="$root/dist"
target="$dist/ActionDraw"

fail() { printf '\n\033[31mNot built: %s\033[0m\n' "$1"; exit 1; }
step() { printf '\n\033[36m== %s\033[0m\n' "$1"; }

# On Windows (Git Bash) the app is ActionDraw.exe; elsewhere bin/ActionDraw.
case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*) exe=".exe"; launcher="ActionDraw.exe" ;;
    *) exe=""; launcher="bin/ActionDraw" ;;
esac

# A JDK 17 or newer, with jpackage: Gradle runs on it, and it packs the app with its own runtime.
java_home="${JAVA_HOME:-}"
# Git Bash sees JAVA_HOME as Windows has it, C:\...: as a path of its own, /c/...
if [ -n "$java_home" ] && command -v cygpath >/dev/null 2>&1; then
    java_home="$(cygpath -u "$java_home")"
    java_home="${java_home%/}"
fi
if [ -z "$java_home" ] && command -v java >/dev/null 2>&1; then
    java_home="$(cd "$(dirname "$(readlink -f "$(command -v java)")")/.." && pwd)"
fi
[ -n "$java_home" ] && [ -x "$java_home/bin/java$exe" ] ||
    fail "no Java found. Install a JDK 17 (for example Temurin 17, adoptium.net) and set JAVA_HOME to it."
version_line="$("$java_home/bin/java$exe" -version 2>&1 | head -n 1)"
major="$(printf '%s' "$version_line" | sed -E 's/.*version "(1\.)?([0-9]+).*/\2/')"
case "$major" in ''|*[!0-9]*) major=0 ;; esac
[ "$major" -ge 17 ] ||
    fail "the Java at $java_home is $version_line - a JDK 17 or newer is needed (for example Temurin 17). Set JAVA_HOME to it."
[ -x "$java_home/bin/jpackage$exe" ] ||
    fail "the Java at $java_home has no jpackage: it is a runtime, not a JDK. Install a JDK 17 and set JAVA_HOME to it."
export JAVA_HOME="$java_home"

cd "$root"
if [ "$full" = true ]; then
    step "Tests and lint (--full)"
    ./gradlew test ktlintCheck || fail "the tests or the lint failed - see Gradle's report above."
fi

step "Building the app"
./gradlew :app:desktop:createDistributable || fail "Gradle failed - see its message above."
[ -e "$image/$launcher" ] || fail "Gradle finished, but there is no app in $image."

step "Into dist"
# Moved aside first: that fails whole while anything in it is in use, where deleting would leave
# half of it behind.
old="$dist/ActionDraw.old"
rm -rf "$old"
if [ -e "$target" ]; then
    mv "$target" "$old" 2>/dev/null ||
        fail "$target could not be replaced - is ActionDraw running from there? Close it and build again."
fi
mkdir -p "$dist"
cp -R "$image" "$target"
rm -rf "$old"

size="$(du -sh "$target" | cut -f1)"
printf '\n\033[32mActionDraw is in %s (%s).\033[0m\n' "$target" "$size"
echo "Start it with $target/$launcher - or copy the folder anywhere and start it there."
