#!/bin/bash
# test-all.sh [--quick] [--build-only] [pattern]: builds and runs every test the repository lists in tools/tests.txt, one command, and
# fails when any test fails, hangs, or checks nothing (cc-ue-core docs/workflow.md, "Tests"; overnight review, 1 Jan 2027).
# --build-only only builds (--quick --build-only: the quick build; the merge check without the private scenarios).
# --quick runs only the tests marked "| quick" (the few minutes the merge check runs: .github/workflows/quick-tests.yml;
# public repositories use no Actions minutes), with the quick-build: line when there is one.
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
#
# tools/tests.txt, one entry per line ('#' starts a comment):
#   build: <shell>            run once with $OUT (class folder) and $V (Vassal lib) set; must put the classes in $OUT
#   quick-build: <shell>      the build for --quick, when it can be shorter (default: build:)
#   classpath: <extra>        added after $OUT on the class path (default "$V/*")
#   <main class> [args...]    a test; it passes only with exit 0 and "ALL OK" in its output
#     | may-skip: <reason>    it may print a "skip" line (a part that needs a server, ffmpeg, a window manager...)
#     | wm                    run under openbox (window-manager tests)
#     | timeout: <seconds>    longer than the default 300
#     | quick                 in the quick set (--quick; the merge check): fast, and needs no art, window manager or server
# A test that prints a line with "skip" (any case) and has no may-skip FAILS: it checked less than it says. A test that
# prints nothing but "ALL OK"... passes; keep each test's own checks honest.
set -u
cd "$(git -C "$(dirname "$0")" rev-parse --show-toplevel 2>/dev/null || (cd "$(dirname "$0")/.." && pwd))" || exit 2
LIST=tools/tests.txt
[ -f "$LIST" ] || { echo "test-all: no $LIST"; exit 2; }
QUICK=0; ONLYBUILD=0
[ "${1:-}" = "--quick" ] && { QUICK=1; shift; }
[ "${1:-}" = "--build-only" ] && { ONLYBUILD=1; shift; }
PAT="${1:-}"
V=${VASSAL_LIB:-$(bash tools/vassal-lib.sh 2>/dev/null || bash templates/repo/tools/vassal-lib.sh)}
export V
OUT=$(mktemp -d "${TMPDIR:-/tmp}/ccue-tests.XXXXXX"); export OUT
LOGS="${TMPDIR:-/tmp}/ccue-test-logs/$(basename "$(pwd)")"; rm -rf "$LOGS"; mkdir -p "$LOGS"   # kept: each test's output
trap 'rm -rf "$OUT"' EXIT
CP_EXTRA='$V/*'
BUILD=""; QBUILD=""
while IFS= read -r line; do
  case "$line" in build:*) BUILD="${line#build:}";; quick-build:*) QBUILD="${line#quick-build:}";; classpath:*) CP_EXTRA="${line#classpath:}";; esac
done < "$LIST"
[ $QUICK = 1 ] && [ -n "$QBUILD" ] && BUILD="$QBUILD"
[ -n "$BUILD" ] || { echo "test-all: $LIST has no build: line"; exit 2; }
echo "test-all: building"
if ! bash -c "$BUILD" > "$LOGS/build.txt" 2>&1 || grep -q ': error:' "$LOGS/build.txt"; then
  { grep -E 'error' "$LOGS/build.txt" | head -20; } || true; grep -qE 'error' "$LOGS/build.txt" || tail -15 "$LOGS/build.txt"; echo "test-all: BUILD FAILED"; exit 3
fi
[ $ONLYBUILD = 1 ] && { echo "test-all: built (--build-only)"; echo "ALL OK"; exit 0; }
CP_EXTRA="${CP_EXTRA#"${CP_EXTRA%%[![:space:]]*}"}"; CP="$OUT:${CP_EXTRA//\$V/$V}"   # $V/* stays a Java wildcard
HAVE_X=0; command -v xvfb-run >/dev/null 2>&1 && HAVE_X=1
pass=0; fail=0; failed=()
while IFS= read -r line; do
  line="${line%%#*}"; line="$(echo "$line" | sed 's/[[:space:]]*$//')"
  [ -z "$line" ] && continue
  case "$line" in build:*|quick-build:*|classpath:*) continue;; esac
  spec="${line%%|*}"; opts=""; [ "$spec" != "$line" ] && opts="${line#*|}"
  set -- $spec; cls="$1"; shift
  [ -n "$PAT" ] && [[ "$cls" != *$PAT* ]] && continue
  if [ $QUICK = 1 ]; then q=0; IFS='|' read -ra parts <<< "$opts"; for o in "${parts[@]}"; do [ "$(echo $o)" = quick ] && q=1; done; [ $q = 1 ] || continue; fi
  mayskip=0; wm=0; to=300
  [[ "$opts" == *may-skip:* ]] && mayskip=1
  [[ "$opts" == *wm* ]] && wm=1
  [[ "$opts" =~ timeout:[[:space:]]*([0-9]+) ]] && to="${BASH_REMATCH[1]}"
  log="$LOGS/$cls.txt"
  if [ $HAVE_X = 1 ]; then
    if [ $wm = 1 ]; then timeout "$to" xvfb-run -a bash -c "openbox >/dev/null 2>&1 & sleep 1; java -cp '$CP' $cls $*" > "$log" 2>&1
    else timeout "$to" xvfb-run -a java -cp "$CP" "$cls" "$@" > "$log" 2>&1; fi
  else timeout "$to" java -Djava.awt.headless=true -cp "$CP" "$cls" "$@" > "$log" 2>&1; fi
  rc=$?
  why=""
  if [ $rc = 124 ]; then why="hung (over ${to}s)"
  elif [ $rc != 0 ]; then why="exit $rc"
  elif ! grep -q 'ALL OK' "$log"; then why="no ALL OK"
  elif [ $mayskip = 0 ] && grep -qi 'skip' "$log"; then why="skipped a part: $(grep -i -m1 'skip' "$log" | cut -c1-100)"
  fi
  if [ -z "$why" ]; then pass=$((pass+1)); else fail=$((fail+1)); failed+=("$cls: $why"); echo "FAIL $cls: $why"; grep -m3 FAIL "$log" | sed 's/^/     /'; fi
done < "$LIST"
# every test class with a main is listed, run or "# not run:"
if [ -z "$PAT" ] && [ $QUICK = 0 ]; then
  for f in $(grep -rlE 'static void main' --include='*Test.java' --include='*Check.java' $(ls -d */test harness 2>/dev/null | sort -u) 2>/dev/null); do
    pk=$(sed -n 's/^package \(.*\);/\1/p' "$f" | head -1); c=${pk:+$pk.}$(basename "$f" .java)   # (no package: the bare name)
    grep -qE "^[#[:space:]]*(not run: )?$c\b" "$LIST" || grep -qE "^$c\b" "$LIST" || { fail=$((fail+1)); failed+=("$c: not in $LIST"); echo "FAIL $c: not in $LIST"; }
  done
fi
echo "test-all: $pass passed, $fail failed"
[ $QUICK = 1 ] && [ $pass = 0 ] && [ $fail = 0 ] && { echo "test-all: no test is marked | quick in $LIST"; exit 0; }
[ $fail = 0 ] && echo "ALL OK" && exit 0
printf '  %s\n' "${failed[@]}"; echo "test-all: each test's output is in $LOGS"; exit 1
