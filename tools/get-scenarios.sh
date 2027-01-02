#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
# Neptune's scenarios are Mark McGilchrist's, not part of the public code: they live in the private art repo
# (art-gmt, cc-neptune/art/scenarios). This fetches them (tools/get-art.sh) and copies them to
# engine/src/ccnepue/scenarios/, which is git-ignored, so the build and the tests find them where they always did.
set -euo pipefail
cd "$(dirname "$0")/.."
DIR=$(bash tools/get-art.sh | tail -1)
mkdir -p engine/src/ccnepue/scenarios
cp "$DIR"/scenarios/* engine/src/ccnepue/scenarios/
echo "scenarios: $(ls engine/src/ccnepue/scenarios | wc -l) files from $DIR/scenarios"
# The scenarios' text in the module's languages (art-gmt cc-neptune/art/i18n, checked by get-art.sh): built into
# git-ignored bundles.
rm -rf tools/i18n/scen; mkdir -p tools/i18n/scen
if [ -d "$DIR/i18n" ]; then cp "$DIR"/i18n/*.scen.json tools/i18n/scen/ 2>/dev/null || true; fi
python3 tools/i18n/scen.py write >/dev/null && echo "scenario text: $(ls tools/i18n/scen | grep -vc "^en\.") languages from $DIR/i18n"
