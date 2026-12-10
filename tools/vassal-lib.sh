#!/bin/bash
# Prints the VASSAL lib folder the UE builds and tests compile against (cc-ue-core docs/repo-standard.md, "VASSAL").
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
# Order: $VASSAL_LIB if set; else the newest VASSAL 3.8.x under $VASSAL_HOME (default /home/claude/vassal); else
# VASSAL 3.8.1 is downloaded there from GitHub. Modules keep <VassalVersion>3.8.0</VassalVersion> in moduledata and use
# nothing newer than 3.8.0's API, so they run on 3.8.0 and later.
set -euo pipefail
if [ -n "${VASSAL_LIB:-}" ]; then echo "$VASSAL_LIB"; exit 0; fi
H=${VASSAL_HOME:-/home/claude/vassal}; WANT=3.8.1
best=$(ls -d "$H"/VASSAL-3.8.*/lib 2>/dev/null | sort -V | tail -1 || true)
if [ -z "$best" ]; then
  mkdir -p "$H"; tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  curl -sSfL -o "$tmp/v.tar.bz2" "https://github.com/vassalengine/vassal/releases/download/$WANT/VASSAL-$WANT-linux.tar.bz2" >&2
  tar -xjf "$tmp/v.tar.bz2" -C "$H"; best="$H/VASSAL-$WANT/lib"
fi
echo "$best"
