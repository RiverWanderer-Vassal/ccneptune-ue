#!/bin/bash
# Fails if the module's code uses a JDK-internal API (cc-ue-core docs/repo-standard.md, "VASSAL": "No JDK internals").
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
# Why (CCA 0.1.143, Mark's Marathon game, 22 Nov 2026; vassal-module-issues #70): VASSAL 3.8.2 runs on its own bundled Java
# (26), and a module's classes are loaded by VASSAL's DataArchive, which could not load sun.misc.Unsafe: Finish movement
# did nothing. Standard Java (java.*, javax.*) and VASSAL's own API only. Allowed: com.sun.management (the
# OperatingSystemMXBean free-memory figure, always behind a catch of Throwable).
# Usage: tools/jdk-check.sh [source roots...]   (default: every *.java under engine vassal core ui harness)
set -uo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); cd "$ROOT"
dirs=("$@"); [ ${#dirs[@]} -eq 0 ] && for d in engine vassal core ui harness; do [ -d "$d" ] && dirs+=("$d"); done
[ ${#dirs[@]} -eq 0 ] && { echo "JDK CHECK: no sources"; exit 0; }
# perl, not grep -P: macOS grep has no -P and failed silently, so the check said OK on a Mac (CCA 0.1.260, 1 Dec 2026)
command -v perl >/dev/null || { echo "JDK CHECK FAILED: perl is needed"; exit 1; }
hits=$(find "${dirs[@]}" -name '*.java' -type f -print0 | xargs -0 perl -ne 'next if m{^\s*(//|\*|/\*)}; print "$ARGV:$.:$_" if /(^|[^A-Za-z0-9_."])(sun\.(misc|reflect|nio\.ch|security|awt|font)\b|jdk\.internal\b|com\.sun\.(?!management\b)[a-z])/; close ARGV if eof')
[ $? -le 1 ] || { echo "JDK CHECK FAILED: could not read the sources"; exit 1; }
if [ -n "$hits" ]; then
  echo "JDK CHECK FAILED: JDK-internal APIs (VASSAL's bundled Java may not load them; use standard Java):"; echo "$hits"; exit 1
fi
echo "JDK CHECK OK (no JDK internals in ${dirs[*]})"
