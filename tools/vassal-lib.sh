#!/bin/bash
# Prints the VASSAL lib folder the UE builds and tests compile against (cc-ue-core docs/repo-standard.md, "VASSAL").
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
# Order: $VASSAL_LIB if set; else the newest VASSAL 3.8.x under $VASSAL_HOME (default /home/claude/vassal, or
# ~/.ccue-vassal where there is no /home/claude); on a Mac, else the stock /Applications/VASSAL*.app with the highest
# version number (never "VASSAL Big Mac" or "VASSAL BigMac", Mark's test build: Mark, 8 Dec 2026; never a SNAPSHOT build); else VASSAL 3.8.1 is downloaded into $VASSAL_HOME from GitHub
# (Medieval thread, 30 Dec 2026: the first Mac run stopped at "mkdir: /home/claude"). Modules keep <VassalVersion>3.8.0</VassalVersion> in moduledata and use
# nothing newer than 3.8.0's API, so they run on 3.8.0 and later.
set -euo pipefail
if [ -n "${VASSAL_LIB:-}" ]; then echo "$VASSAL_LIB"; exit 0; fi
if [ -d /home/claude ]; then H=${VASSAL_HOME:-/home/claude/vassal}; else H=${VASSAL_HOME:-$HOME/.ccue-vassal}; fi; WANT=3.8.1
# Each stock Vassal app as "<version><TAB><jar folder>". A function, not inside $( ): the Mac's bash 3.2 cannot parse a
# case statement inside $( ) (Samurai Battles, iMac, 30 Dec 2026: "syntax error" at this loop).
mac_apps() {
for app in /Applications/VASSAL*.app; do
    [ -d "$app" ] || continue
    case "$app" in *[Bb][Ii][Gg][Mm][Aa][Cc]*|*[Bb][Ii][Gg]\ [Mm][Aa][Cc]*|*SNAPSHOT*|*[Ss]napshot*) continue;; esac   # "VASSAL BigMac.app" too (CCSB, 30 Dec 2026)
    v=$(basename "$app" | grep -oE '[0-9]+\.[0-9]+(\.[0-9]+)?' | head -1)
    [ -n "$v" ] || v=$(/usr/libexec/PlistBuddy -c "Print CFBundleShortVersionString" "$app/Contents/Info.plist" 2>/dev/null || true)
    # 3.8 or later only (the modules compile against 3.8's API; coordinator, 30 Dec 2026: the iMac's "VASSAL 3.7.30.app"
    # was picked over "VASSAL.app", which names no version in its name)
    case "$v" in 3.8|3.8.*|3.9*|[4-9].*|[1-9][0-9]*) ;; *) continue;; esac
    for j in "$app/Contents/Resources/Java" "$app/Contents/Resources/Java/lib"; do
      if [ -f "$j/Vengine.jar" ]; then printf '%s\t%s\n' "${v:-0}" "$j"; break; fi
    done
done
}
best=$(ls -d "$H"/VASSAL-3.8.*/lib 2>/dev/null | sort -V | tail -1 || true)
if [ -z "$best" ] && [ "$(uname)" = Darwin ]; then   # a stock Vassal app: its jars are in Contents/Resources/Java
  # newest by version number, never a SNAPSHOT or Big Mac build (Medieval thread, 30 Dec 2026: name order picked
  # "VASSAL-3.8.2-SNAPSHOT-....app" over "VASSAL 3.8.4.app", as "-" sorts before " ")
  best=$(mac_apps | sort -t "$(printf '\t')" -k1,1 -V -r | head -1 | cut -f2-)
fi
if [ -z "$best" ]; then
  mkdir -p "$H"; tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  curl -sSfL -o "$tmp/v.tar.bz2" "https://github.com/vassalengine/vassal/releases/download/$WANT/VASSAL-$WANT-linux.tar.bz2" >&2
  tar -xjf "$tmp/v.tar.bz2" -C "$H"; best="$H/VASSAL-$WANT/lib"
fi
echo "$best"
