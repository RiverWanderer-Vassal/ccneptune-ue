#!/bin/bash
# Prints the VASSAL lib folder the UE builds and tests compile against (cc-ue-core docs/repo-standard.md, "VASSAL").
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
# Order: $VASSAL_LIB if set; else the newest VASSAL 3.8.x under $VASSAL_HOME (default /home/claude/vassal, or
# ~/.ccue-vassal where there is no /home/claude); on a Mac, else /Applications/VASSAL.app only (no other VASSAL*.app,
# and a clear stop if it is missing); elsewhere VASSAL 3.8.1 is downloaded into $VASSAL_HOME from GitHub
# (Medieval thread, 30 Dec 2026: the first Mac run stopped at "mkdir: /home/claude"). Modules keep <VassalVersion>3.8.0</VassalVersion> in moduledata and use
# nothing newer than 3.8.0's API, so they run on 3.8.0 and later.
set -euo pipefail
if [ -n "${VASSAL_LIB:-}" ]; then echo "$VASSAL_LIB"; exit 0; fi
if [ -d /home/claude ]; then H=${VASSAL_HOME:-/home/claude/vassal}; else H=${VASSAL_HOME:-$HOME/.ccue-vassal}; fi; WANT=3.8.1
# On a Mac: /Applications/VASSAL.app alone, the stock Vassal Mark installs (Mark's rule: stock Vassal only). Every other
# VASSAL*.app is skipped, whatever its version: "VASSAL Big Mac"/"BigMac" (his test build, Mark 8 Dec 2026), SNAPSHOT
# builds, "VASSAL 3.7.30.app", and "VASSAL Notes Issue.app" (Samurai Battles thread, 2 Jan 2027: the iMac compiled
# against it). Its jars are in Contents/Resources/Java; it must be 3.8 or later (the modules use 3.8's API).
STOCK=${VASSAL_APP:-/Applications/VASSAL.app}   # VASSAL_APP: for tests only
mac_stock() {
  [ -d "$STOCK" ] || return 0
  local v j
  v=$(/usr/libexec/PlistBuddy -c "Print CFBundleShortVersionString" "$STOCK/Contents/Info.plist" 2>/dev/null || true)
  case "$v" in 3.8|3.8.*|3.9*|[4-9].*|[1-9][0-9]*) ;; *) echo "vassal-lib.sh: $STOCK is Vassal ${v:-of unknown version}; the UE builds need 3.8 or later. Install the current Vassal from vassalengine.org as VASSAL.app, or set VASSAL_LIB." >&2; exit 1;; esac
  for j in "$STOCK/Contents/Resources/Java" "$STOCK/Contents/Resources/Java/lib"; do
    if [ -f "$j/Vengine.jar" ]; then echo "$j"; return 0; fi
  done
}
best=$(ls -d "$H"/VASSAL-3.8.*/lib 2>/dev/null | sort -V | tail -1 || true)
if [ -z "$best" ] && [ "$(uname)" = Darwin ]; then
  best=$(mac_stock)
  if [ -z "$best" ]; then
    echo "vassal-lib.sh: no stock Vassal at $STOCK (other VASSAL*.app copies are never used: stock Vassal only). Install Vassal from vassalengine.org as /Applications/VASSAL.app, or set VASSAL_LIB to its jar folder." >&2
    exit 1
  fi
fi
if [ -z "$best" ]; then
  mkdir -p "$H"; tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  curl -sSfL -o "$tmp/v.tar.bz2" "https://github.com/vassalengine/vassal/releases/download/$WANT/VASSAL-$WANT-linux.tar.bz2" >&2
  tar -xjf "$tmp/v.tar.bz2" -C "$H"; best="$H/VASSAL-$WANT/lib"
fi
echo "$best"
