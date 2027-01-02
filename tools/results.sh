#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
# Results recording (cc-ue-core docs/results.md): build the core results classes, this game and its hooks, then run.
#   tools/results.sh summarise <vlog folder> [--csv games.csv --out json/]
#   tools/results.sh soak <games per scenario> <scenario files>...
# Needs tools/dev_build.sh first (build/mod). The hooks are not packaged in the module until it builds against core.
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); CORE=$ROOT/core; OUT=$ROOT/build/results   # core at the pinned release (tools/sync-core.sh)
rm -rf $OUT && mkdir -p $OUT
javac -Xlint:-options --release 11 -nowarn -cp "$ROOT/build/mod" -d $OUT $(find $CORE/engine/src/ccue/results -name '*.java') $(find $ROOT/results/src $ROOT/results/test -name '*.java') 2>&1 | grep -v "^Note" || true
CP="$OUT:$ROOT/build/mod:$(ls "$("$(dirname "$0")/vassal-lib.sh")"/xz-*.jar 2>/dev/null | head -1)"   # VASSAL 3.8 saves are XZ-compressed
case "$1" in
  summarise) shift; java -cp "$CP" ccue.results.Summarise ccnepue.results.CCAResults "$@" ;;
  soak) shift; java -cp "$CP" ccnepue.results.ResultsSoak "$@" ;;
  *) echo "usage: tools/results.sh summarise|soak ..."; exit 2 ;;
esac
