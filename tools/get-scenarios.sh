#!/bin/bash
# Neptune's scenarios are Mark McGilchrist's, not part of the public code: they live in the private art repo
# (art-gmt, cc-neptune/art/scenarios). This fetches them (tools/get-art.sh) and copies them to
# engine/src/ccnepue/scenarios/, which is git-ignored, so the build and the tests find them where they always did.
set -euo pipefail
cd "$(dirname "$0")/.."
DIR=$(bash tools/get-art.sh | tail -1)
mkdir -p engine/src/ccnepue/scenarios
cp "$DIR"/scenarios/* engine/src/ccnepue/scenarios/
echo "scenarios: $(ls engine/src/ccnepue/scenarios | wc -l) files from $DIR/scenarios"
