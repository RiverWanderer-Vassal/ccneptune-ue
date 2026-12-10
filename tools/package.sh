#!/bin/bash
# Build build/CCNeptuneUltimate.vmod: engine + UI + VASSAL classes, scenarios, i18n, art (as built by build_art.py,
# copied unchanged), buildFile, moduledata, CHANGELOG, CREDITS; and the full source as a git bundle beside it.
#   tools/package.sh [version]      (commit first: the bundle holds the committed history)
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
VER=${1:-0.0.1}
[ -d "$ROOT/art" ] || { echo "art/ missing: run python3 -I tools/build_art.py <v4 module dir> art"; exit 1; }
sed -i "s/public static final String VERSION = \"[^\"]*\"/public static final String VERSION = \"$VER\"/" $ROOT/vassal/src/ccnepue/vassal/CCNepUEModule.java
rm -rf $ROOT/build/mod $ROOT/build/vmod && mkdir -p $ROOT/build/mod $ROOT/build/vmod/images
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
[ -f $ROOT/engine/src/ccnepue/scenarios/catalogue.tsv ] || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccnepue/i18n $ROOT/build/mod/ccnepue/scenarios
cp $ROOT/engine/src/ccnepue/i18n/*.properties $ROOT/build/mod/ccnepue/i18n/
cp $ROOT/engine/src/ccnepue/scenarios/*.txt $ROOT/engine/src/ccnepue/scenarios/*.tsv $ROOT/build/mod/ccnepue/scenarios/
cp -r $ROOT/build/mod/ccnepue $ROOT/build/mod/ccue $ROOT/build/vmod/   # the game and the shared core (ccue.*)
cp $ROOT/art/* $ROOT/build/vmod/images/
sed "s/@VERSION@/$VER/" $ROOT/module/buildFile.xml > $ROOT/build/vmod/buildFile.xml
sed "s/@VERSION@/$VER/; s/@DATE@/$(date +%s)000/" $ROOT/module/moduledata > $ROOT/build/vmod/moduledata
mkdir -p $ROOT/build/vmod/src && (cd $ROOT && tar cf - engine/src engine/test vassal/src core module harness tools/*.py tools/*.sh tools/scen/*.py README.md docs 2>/dev/null) | (cd $ROOT/build/vmod/src && tar xf -)   # the code only
rm -f $ROOT/build/CCNeptuneUltimate.vmod
(cd $ROOT/build/vmod && cp $ROOT/module/CHANGELOG.txt $ROOT/module/CREDITS.txt $ROOT/module/LICENSE.txt . && zip -qr -X ../CCNeptuneUltimate.vmod buildFile.xml moduledata images ccnepue ccue src CHANGELOG.txt CREDITS.txt LICENSE.txt)
ls -la $ROOT/build/CCNeptuneUltimate.vmod
(cd $ROOT && git bundle create -q $ROOT/build/ccnepue-src.bundle --all) && ls -la $ROOT/build/ccnepue-src.bundle
