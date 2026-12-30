#!/bin/bash
# Prints the VASSAL lib folder the UE builds and tests compile against (cc-ue-core docs/repo-standard.md, "VASSAL").
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
# Order: $VASSAL_LIB if set; else the newest VASSAL 3.8.x under $VASSAL_HOME (default /home/claude/vassal, or
# ~/.ccue-vassal where there is no /home/claude); on a Mac, else the newest stock /Applications/VASSAL*.app (never
# "VASSAL Big Mac", Mark's test build: Mark, 8 Dec 2026); else VASSAL 3.8.1 is downloaded into $VASSAL_HOME from GitHub
# (Medieval thread, 30 Dec 2026: the first Mac run stopped at "mkdir: /home/claude"). Modules keep <VassalVersion>3.8.0</VassalVersion> in moduledata and use
# nothing newer than 3.8.0's API, so they run on 3.8.0 and later.
set -euo pipefail
if [ -n "${VASSAL_LIB:-}" ]; then echo "$VASSAL_LIB"; exit 0; fi
if [ -d /home/claude ]; then H=${VASSAL_HOME:-/home/claude/vassal}; else H=${VASSAL_HOME:-$HOME/.ccue-vassal}; fi; WANT=3.8.1
best=$(ls -d "$H"/VASSAL-3.8.*/lib 2>/dev/null | sort -V | tail -1 || true)
if [ -z "$best" ] && [ "$(uname)" = Darwin ]; then   # a stock Vassal app: its jars are in Contents/Resources/Java
  for app in $(ls -d /Applications/VASSAL*.app 2>/dev/null | grep -vi "big mac" | sed 's/ /%20/g' | sort -V -r); do
    app=${app//%20/ }
    for j in "$app/Contents/Resources/Java" "$app/Contents/Resources/Java/lib"; do
      if [ -f "$j/Vengine.jar" ]; then best=$j; break 2; fi
    done
  done
fi
if [ -z "$best" ]; then
  mkdir -p "$H"; tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  curl -sSfL -o "$tmp/v.tar.bz2" "https://github.com/vassalengine/vassal/releases/download/$WANT/VASSAL-$WANT-linux.tar.bz2" >&2
  tar -xjf "$tmp/v.tar.bz2" -C "$H"; best="$H/VASSAL-$WANT/lib"
fi
echo "$best"
