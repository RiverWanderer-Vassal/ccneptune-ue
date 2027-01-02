#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
# Build build/CCNeptuneUltimate.vmod: engine + UI + VASSAL classes, scenarios, i18n, art (as built by build_art.py,
# copied unchanged), buildFile, moduledata, CHANGELOG, CREDITS; and the full source as a git bundle beside it.
#   tools/package.sh [version]      (commit first: the bundle holds the committed history)
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
VER=${1:-0.0.1}
python3 "$ROOT/tools/standards_check.py" || exit 1   # core standards register (v0.163.0): standards-owed.txt lists what is still owed
[ -d "$ROOT/art" ] || { echo "art/ missing: run python3 -I tools/build_art.py <v4 module dir> art"; exit 1; }
sed -i "s/public static final String VERSION = \"[^\"]*\"/public static final String VERSION = \"$VER\"/" $ROOT/vassal/src/ccnepue/vassal/CCNepUEModule.java
rm -rf $ROOT/build/mod $ROOT/build/vmod && mkdir -p $ROOT/build/mod $ROOT/build/vmod/images $ROOT/build/vmod/art $ROOT/build/vmod/sounds
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>"$ROOT/build/javac.log" || { grep -v "Picked up\|^Note" "$ROOT/build/javac.log"; echo "compile failed: build stopped"; exit 1; }; grep -v "Picked up\|^Note" "$ROOT/build/javac.log" || true   # a failed compile stops the build
[ -f $ROOT/engine/src/ccnepue/scenarios/catalogue.tsv ] || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccnepue/i18n $ROOT/build/mod/ccnepue/scenarios
cp $ROOT/engine/src/ccnepue/i18n/*.properties $ROOT/build/mod/ccnepue/i18n/
cp $ROOT/engine/src/ccnepue/scenarios/*.txt $ROOT/engine/src/ccnepue/scenarios/*.tsv $ROOT/build/mod/ccnepue/scenarios/
cp -r $ROOT/build/mod/ccnepue $ROOT/build/mod/ccue $ROOT/build/vmod/   # the game and the shared core (ccue.*)
# core standard "Art outside images/": pictures in art/, sounds in sounds/, so Vassal tiles nothing on a new build's first
# opening; images/ keeps only the buildFile's aboutImage. The art loaders read art/ and sounds/ (images/ for older builds).
for f in "$ROOT"/art/*; do case "$(printf %s "$f" | tr "[:upper:]" "[:lower:]")" in *.wav|*.mp3|*.ogg|*.aif|*.aiff) cp "$f" $ROOT/build/vmod/sounds/ ;; *) cp "$f" $ROOT/build/vmod/art/ ;; esac; done
cp $ROOT/art/ue_tile.png $ROOT/build/vmod/images/
sed "s/@VERSION@/$VER/" $ROOT/module/buildFile.xml > $ROOT/build/vmod/buildFile.xml
sed "s/@VERSION@/$VER/; s/@DATE@/$(date +%s)000/" $ROOT/module/moduledata > $ROOT/build/vmod/moduledata
rm -f $ROOT/build/CCNeptuneUltimate.vmod
# the full licence texts travel with every copy of the module (LICENSE-FAN-MODULE.md, section 1.4; Mark, 2 Jan 2027)
(cd $ROOT/build/vmod && cp $ROOT/module/CHANGELOG.txt $ROOT/module/CREDITS.txt $ROOT/module/LICENSE.txt $ROOT/LICENSE-FAN-MODULE.md $ROOT/LICENSE-LGPL-2.1.txt . && zip -qr -X ../CCNeptuneUltimate.vmod buildFile.xml moduledata images art sounds ccnepue ccue CHANGELOG.txt CREDITS.txt LICENSE.txt LICENSE-FAN-MODULE.md LICENSE-LGPL-2.1.txt)
ls -la $ROOT/build/CCNeptuneUltimate.vmod
(cd $ROOT && git bundle create -q $ROOT/build/ccnepue-src.bundle --all) && ls -la $ROOT/build/ccnepue-src.bundle
python3 "$ROOT/../riverwanderer-vassal/cc-ue-core/tools/package-check.py" $ROOT/build/CCNeptuneUltimate.vmod 2>/dev/null || python3 "$ROOT/../cc-ue-core/tools/package-check.py" $ROOT/build/CCNeptuneUltimate.vmod || true   # core package check: no source, sounds only in sounds/
