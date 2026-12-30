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
# On a Mac (Medieval thread, 30 Dec 2026, first run), package.sh's Linux habits are met in the scratch folder, and
# nothing on the Mac is installed or changed: `sed -i` without a suffix (BSD sed reads the script as a suffix), `timeout`
# and `xvfb-run` (not on a Mac; the load check runs on the Mac's own screen, with no Dock icon) get stand-ins on PATH;
# package.sh runs under a bash 4 or later if one is installed; a cc-ue-core clone beside the repo (package-check.py) is
# fetched at the pinned tag into the scratch folder and linked for the build only; Vassal is found by vassal-lib.sh.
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
LINKED=""
cleanup() { [ -n "$LINKED" ] && [ -L "$LINKED" ] && rm -f "$LINKED"; rm -rf "${WORK:?}"; }
trap cleanup EXIT; trap 'exit 130' INT; trap 'exit 143' TERM HUP
export TMPDIR="$WORK/"   # package.sh's mktemp (the load check's home, harness classes) goes here and is removed with it
echo "MAC BUILD: $ROOT, scratch in $WORK (removed at the end)"
BASH_RUN=bash
if [ "$(uname)" = Darwin ]; then
  mkdir -p "$WORK/bin"
  cat > "$WORK/bin/sed" <<'SH'
#!/bin/bash
# GNU-style `sed -i` (no suffix) on BSD sed: edit each file through a temp copy.
if [ "${1:-}" != "-i" ]; then exec /usr/bin/sed "$@"; fi
shift; args=(); files=(); script_given=""
while [ $# -gt 0 ]; do
  case "$1" in -e|-f) args+=("$1" "$2"); script_given=1; shift 2;; -E|-n|-r) args+=("$1"); shift;;
    *) if [ -z "$script_given" ]; then args+=("$1"); script_given=1; else files+=("$1"); fi; shift;; esac
done
for f in "${files[@]}"; do /usr/bin/sed "${args[@]}" "$f" > "$f.ccue-sed" && cat "$f.ccue-sed" > "$f"; rc=$?; rm -f "$f.ccue-sed"; [ $rc -eq 0 ] || exit $rc; done
SH
  cat > "$WORK/bin/timeout" <<'SH'
#!/bin/bash
# timeout SECONDS COMMAND...: perl's alarm (macOS has no timeout).
t=${1%s}; shift; exec perl -e 'alarm shift; exec @ARGV or die "timeout: $ARGV[0]: $!\n"' "$t" "$@"
SH
  cat > "$WORK/bin/xvfb-run" <<'SH'
#!/bin/bash
# xvfb-run [-a] [-s args] COMMAND...: a Mac has a screen; Java runs with no Dock icon or menu bar.
while [ $# -gt 0 ]; do case "$1" in -a) shift;; -s|-n|-e|-f) shift 2;; *) break;; esac; done
if [ "${1:-}" = java ]; then shift; exec java -Dapple.awt.UIElement=true "$@"; fi
exec "$@"
SH
  chmod +x "$WORK/bin/sed" "$WORK/bin/timeout" "$WORK/bin/xvfb-run"
  export PATH="$WORK/bin:$PATH"
  for b in /opt/homebrew/bin/bash /usr/local/bin/bash "$HOME/bin/bash" /opt/local/bin/bash; do
    if [ -x "$b" ] && [ "$("$b" -c 'echo ${BASH_VERSINFO[0]}')" -ge 4 ]; then BASH_RUN=$b; break; fi
  done
  if [ "$BASH_RUN" = bash ] && [ "$(bash -c 'echo ${BASH_VERSINFO[0]}')" -lt 4 ]; then echo "MAC BUILD: the Mac's own bash 3.2 (package.sh must not use bash 4 features such as \${f,,})"; fi
fi
CORE_BESIDE="$(cd "$ROOT/.." && pwd)/cc-ue-core"
if [ ! -e "$CORE_BESIDE" ]; then   # package-check.py and core-drift-check.sh read a cc-ue-core clone beside the repo
  TAG=$(sed -nE 's/^cc-ue-core (v[^ ]+) .*/\1/p' "$ROOT/core/SYNCED_FROM.txt" 2>/dev/null | head -1)
  if [ -n "$TAG" ] && git clone -q --depth 1 --branch "$TAG" https://github.com/RiverWanderer-Vassal/cc-ue-core.git "$WORK/cc-ue-core" 2>/dev/null; then
    ln -s "$WORK/cc-ue-core" "$CORE_BESIDE" && LINKED=$CORE_BESIDE
    echo "MAC BUILD: cc-ue-core $TAG fetched into the scratch folder, linked beside the repo for this build only"
  else echo "MAC BUILD: no cc-ue-core clone beside the repo and none fetched (package.sh may stop at package-check.py)"; fi
fi
export CC_UE_CORE="$CORE_BESIDE"
(cd "$ROOT" && "$BASH_RUN" tools/package.sh "$@"); rc=$?
if [ $rc -eq 0 ]; then
  echo "MAC BUILD OK. Finished files in $ROOT/build:"
  ls -1 "$ROOT"/build/*.vmod "$ROOT"/build/*-Guide.md "$ROOT"/build/*.bundle 2>/dev/null | sed 's/^/  /'
else echo "MAC BUILD FAILED (package.sh exit $rc); nothing delivered, scratch removed"; fi
exit $rc
