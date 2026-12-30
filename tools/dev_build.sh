#!/bin/bash
# Compile engine + UI + VASSAL classes into build/mod with the i18n bundles and scenarios (for tests and Standalone).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
python3 "$ROOT/tools/standards_check.py" || exit 1   # core standards register (v0.163.0)
rm -rf $ROOT/build/mod && mkdir -p $ROOT/build/mod
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
[ -f $ROOT/engine/src/ccnepue/scenarios/catalogue.tsv ] || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccnepue/i18n $ROOT/build/mod/ccnepue/scenarios
cp $ROOT/engine/src/ccnepue/i18n/*.properties $ROOT/build/mod/ccnepue/i18n/
cp $ROOT/engine/src/ccnepue/scenarios/*.txt $ROOT/engine/src/ccnepue/scenarios/*.tsv $ROOT/build/mod/ccnepue/scenarios/
