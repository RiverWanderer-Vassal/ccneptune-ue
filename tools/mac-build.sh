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
# get stand-ins on PATH; `xvfb-run` does not, so package.sh skips the load check and any window test on a Mac (Mark,
# 29 Dec 2026: never run tests on his screen; the cloud's LOADCHECK covers it). MAC_SCREEN_TESTS=1 opts in to running
# them on the Mac's own screen, with no Dock icon (only when Mark asks);
# package.sh runs under a bash 4 or later if one is installed; a cc-ue-core clone beside the repo (package-check.py) is
# fetched at the pinned tag into the scratch folder and linked for the build only; Vassal is found by vassal-lib.sh;
# a JDK 17+ is found or fetched into the scratch folder, and a failed main compile stops the build at once.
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
  if [ "${MAC_SCREEN_TESTS:-}" = 1 ]; then   # opt-in only: these open windows on the Mac's screen
  cat > "$WORK/bin/xvfb-run" <<'SH'
#!/bin/bash
# xvfb-run [-a] [-s args] COMMAND...: a Mac has a screen; Java runs with no Dock icon or menu bar.
while [ $# -gt 0 ]; do case "$1" in -a) shift;; -s|-n|-e|-f) shift 2;; *) break;; esac; done
if [ "${1:-}" = java ]; then shift; exec java -Dapple.awt.UIElement=true "$@"; fi
exec "$@"
SH
  fi
  chmod +x "$WORK"/bin/*
  export PATH="$WORK/bin:$PATH"
  for b in /opt/homebrew/bin/bash /usr/local/bin/bash "$HOME/bin/bash" /opt/local/bin/bash; do
    if [ -x "$b" ] && [ "$("$b" -c 'echo ${BASH_VERSINFO[0]}')" -ge 4 ]; then BASH_RUN=$b; break; fi
  done
  if [ "$BASH_RUN" = bash ] && [ "$(bash -c 'echo ${BASH_VERSINFO[0]}')" -lt 4 ]; then echo "MAC BUILD: the Mac's own bash 3.2 (package.sh must not use bash 4 features such as \${f,,})"; fi
fi
# A JDK 17 or later (Medieval thread, 30 Dec 2026: the MacBook's only JDK was 14, and Vassal's jars are Java 17 classes;
# the Vassal apps bundle a Java runtime but no javac). Use the one on PATH if new enough, else one the Mac has installed
# (java_home), else download Eclipse Temurin 17 into the scratch folder for this build only (removed at the end).
# Never ask macOS's /usr/bin/javac: it is a stub that, with no JDK behind it, offers to install one and hangs (Samurai
# Battles, iMac, 30 Dec 2026: 10 minutes on "/usr/bin/javac -version"). java_home first; every probe is time-limited.
jdk_major() { case "$1" in /usr|/usr/) return;; esac; [ -x "$1/bin/javac" ] || return; timeout 20 "$1/bin/javac" -version 2>&1 | sed -nE 's/^javac ([0-9]+).*/\1/p' | head -1; }
JH=""
if [ -x /usr/libexec/java_home ]; then
  d=$(timeout 20 /usr/libexec/java_home -v 17+ 2>/dev/null || true); [ -n "$d" ] && [ "$(jdk_major "$d")" -ge 17 ] 2>/dev/null && JH=$d
fi
if [ -z "$JH" ] && command -v javac >/dev/null 2>&1 && [ "$(command -v javac)" != /usr/bin/javac ]; then
  d=$(cd "$(dirname "$(command -v javac)")/.." 2>/dev/null && pwd -P); [ -n "$d" ] && [ "$(jdk_major "$d")" -ge 17 ] 2>/dev/null && JH=$d
fi
if [ -z "$JH" ] && [ "$(uname)" = Darwin ]; then
  case "$(uname -m)" in arm64|aarch64) ARCH=aarch64;; *) ARCH=x64;; esac
  echo "MAC BUILD: no JDK 17 or later on this Mac; fetching Eclipse Temurin 17 ($ARCH) into the scratch folder"
  if curl -sSfL -o "$WORK/jdk.tar.gz" "https://api.adoptium.net/v3/binary/latest/17/ga/mac/$ARCH/jdk/hotspot/normal/eclipse" \
     && mkdir -p "$WORK/jdk" && tar -xzf "$WORK/jdk.tar.gz" -C "$WORK/jdk" && rm -f "$WORK/jdk.tar.gz"; then
    d=$(ls -d "$WORK"/jdk/*/Contents/Home 2>/dev/null | head -1); [ -n "$d" ] && [ "$(jdk_major "$d")" -ge 17 ] 2>/dev/null && JH=$d
  fi
fi
if [ -z "$JH" ]; then
  echo "MAC BUILD FAILED: needs a JDK 17 or later (javac). Install one (e.g. Eclipse Temurin 17 from adoptium.net) and run again."
  exit 3
fi
export JAVA_HOME="$JH" PATH="$JH/bin:$PATH"
echo "MAC BUILD: JDK $(jdk_major "$JH") at $JH"
# The main compile must stop the build (Medieval thread, 30 Dec 2026: package.sh's `javac ... || true` went on and
# failed later at "cp: build/mod/ccue: No such file"): a javac into build/mod that fails ends package.sh at once.
mkdir -p "$WORK/bin"
cat > "$WORK/bin/javac" <<SH
#!/bin/bash
"$JH/bin/javac" "\$@"; rc=\$?
if [ \$rc -ne 0 ]; then
  prev=""; for a in "\$@"; do if [ "\$prev" = "-d" ]; then case "\$a" in */build/mod|*/build/mod/) 
    echo "MAC BUILD: the compile failed (javac exit \$rc); stopping the build" >&2; : > "$WORK/compile-failed"
    p=\$(cat "$WORK/package.pid" 2>/dev/null); [ -n "\$p" ] && kill -TERM "\$p" 2>/dev/null;;   # package.sh itself (its children end with their pipes)
  esac; fi; prev=\$a; done
fi
exit \$rc
SH
chmod +x "$WORK/bin/javac"; export PATH="$WORK/bin:$PATH"
CORE_BESIDE="$(cd "$ROOT/.." && pwd)/cc-ue-core"
if [ ! -e "$CORE_BESIDE" ]; then   # package-check.py and core-drift-check.sh read a cc-ue-core clone beside the repo
  TAG=$(sed -nE 's/^cc-ue-core (v[^ ]+) .*/\1/p' "$ROOT/core/SYNCED_FROM.txt" 2>/dev/null | head -1)
  if [ -n "$TAG" ] && git clone -q --depth 1 --branch "$TAG" https://github.com/RiverWanderer-Vassal/cc-ue-core.git "$WORK/cc-ue-core" 2>/dev/null; then
    ln -s "$WORK/cc-ue-core" "$CORE_BESIDE" && LINKED=$CORE_BESIDE
    echo "MAC BUILD: cc-ue-core $TAG fetched into the scratch folder, linked beside the repo for this build only"
  else echo "MAC BUILD: no cc-ue-core clone beside the repo and none fetched (package.sh may stop at package-check.py)"; fi
fi
export CC_UE_CORE="$CORE_BESIDE"
(cd "$ROOT" && exec "$BASH_RUN" -c 'echo $$ > "$0"; exec "$1" tools/package.sh "${@:2}"' "$WORK/package.pid" "$BASH_RUN" "$@"); rc=$?
if [ -e "$WORK/compile-failed" ]; then rc=4; fi
if [ $rc -eq 0 ]; then
  echo "MAC BUILD OK. Finished files in $ROOT/build:"
  ls -1 "$ROOT"/build/*.vmod "$ROOT"/build/*-Guide.md "$ROOT"/build/*.bundle 2>/dev/null | sed 's/^/  /'
elif [ $rc -eq 4 ]; then echo "MAC BUILD FAILED at the compile (errors above); nothing delivered, scratch removed"
else echo "MAC BUILD FAILED (package.sh exit $rc); nothing delivered, scratch removed"; fi
exit $rc
