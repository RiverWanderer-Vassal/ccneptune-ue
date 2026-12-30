#!/bin/bash
# Build a release on a Mac (or anywhere) without leaving working folders behind (cc-ue-core docs/workflow.md,
# "Build jobs: work outside iCloud, clean up"). Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it
# there, not here.
# Why (30 Dec 2026): Mac build jobs had left 11 working folders (ready-..., _tmp-ccaue-..., tmp-build-...) in iCloud,
# some a whole copy of the code and tools; with thousands of items waiting to sync, Mark could not empty the Bin.
# What it does: refuses a checkout inside iCloud, Dropbox or Documents; runs tools/package.sh with every scratch file
# (TMPDIR, the load check's home) in one fresh folder in the system's temp folder; removes that folder when it ends,
# also after a failure or Ctrl-C. The finished files stay in this checkout's build/ (git-ignored): deliver them with
# tools/deliver.sh, which writes only those files into iCloud CCUE.
# Usage: tools/mac-build.sh <version> [more package.sh arguments]
set -uo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
case "$ROOT" in *"Mobile Documents"*|*CloudDocs*|*[Dd]ropbox*|*/Documents/*|*/Desktop/*)
  echo "MAC BUILD: refusing to build in $ROOT (inside iCloud, Dropbox, Documents or Desktop)."
  echo "Clone the repo to an ordinary folder first, e.g. ~/ccue-work/<repo>, and build there."; exit 2;; esac
[ -f "$ROOT/tools/package.sh" ] || { echo "MAC BUILD: no tools/package.sh in $ROOT"; exit 2; }
BASE=${TMPDIR:-/tmp}; BASE=${BASE%/}
case "$BASE" in *"Mobile Documents"*|*CloudDocs*|*[Dd]ropbox*) BASE=/tmp;; esac
WORK=$(mktemp -d "$BASE/ccue-build.XXXXXX") || { echo "MAC BUILD: cannot make a working folder"; exit 2; }
cleanup() { rm -rf "${WORK:?}"; }
trap cleanup EXIT; trap 'exit 130' INT; trap 'exit 143' TERM HUP
export TMPDIR="$WORK/"   # package.sh's mktemp (the load check's home, harness classes) goes here and is removed with it
echo "MAC BUILD: $ROOT, scratch in $WORK (removed at the end)"
(cd "$ROOT" && bash tools/package.sh "$@"); rc=$?
if [ $rc -eq 0 ]; then
  echo "MAC BUILD OK. Finished files in $ROOT/build:"
  ls -1 "$ROOT"/build/*.vmod "$ROOT"/build/*-Guide.md "$ROOT"/build/*.bundle 2>/dev/null | sed 's/^/  /'
else echo "MAC BUILD FAILED (package.sh exit $rc); nothing delivered, scratch removed"; fi
exit $rc
