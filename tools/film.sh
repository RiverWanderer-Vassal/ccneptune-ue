#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
# A finished game as a video (ccnepue.ui.GameFilm): replays a CCNep UE log or save step by step and films the screen.
#   tools/film.sh <game.vlog|.vsav> <out dir> [-Dw=1920 -Dh=1080 -Dfrom=N -Dto=N -Dfast=1 -Dscreen=1]
# Needs tools/dev_build.sh first (build/mod), the art in art/, and ffmpeg for the .mp4 (without it: the frames,
# frames.ffconcat and game.srt, for ffmpeg elsewhere). Writes <out dir>/game.mp4 with the battle log as a subtitle track.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
IN=${1:?usage: tools/film.sh <log or save> <out dir> [-D options]}; OUT=${2:?usage: tools/film.sh <log or save> <out dir>}; shift 2
exec java -Djava.awt.headless=true -Dccnepue.art="$ROOT/art" "$@" -cp "$ROOT/build/mod:$V/*" ccnepue.ui.GameFilm "$IN" "$OUT"
