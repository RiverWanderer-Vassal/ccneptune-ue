#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Fetches this module's publisher art from its private art repo (docs/core-rules.md, "Art"; Mark, 2026-12-09:
# one private repo per publisher, <game>/art/ is exactly what the build reads as ART_DIR).
# module.json: "art": {"repo": "RiverWanderer-Vassal/art-vento-nuovo", "path": "waterloo-200/art"}
# A shallow, sparse clone of just that path into a cache outside the module, never under iCloud, Dropbox or
# Documents:  ${VASSAL_ART_CACHE:-~/.cache/vassal-module-art}/<repo name>  (one clone per publisher repo,
# shared by that publisher's modules). Run again to update. Checks <game>/MANIFEST.sha256 when there is one.
#   tools/get-art.sh            fetch or update; prints the art folder on its last line
#   tools/get-art.sh --dir      only print where the art folder is (nothing fetched; empty without "art")
set -euo pipefail
cd "$(dirname "$0")/.."
read -r REPO APATH < <(python3 -c "
import json; a = json.load(open('module.json')).get('art') or {}
print(a.get('repo', '-'), a.get('path', '-'))")
[ "$REPO" != "-" ] && [ "$APATH" != "-" ] || { [ "${1:-}" = --dir ] && exit 0; echo "no \"art\" in module.json"; exit 2; }
CACHE=${VASSAL_ART_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/vassal-module-art}
CACHE=${CACHE/#\~/$HOME}
case "$CACHE" in *"Mobile Documents"*|*[Dd]ropbox*|*/Documents/*|*/Documents) echo "refusing an art cache under iCloud, Dropbox or Documents: $CACHE"; exit 2;; esac
CLONE="$CACHE/${REPO##*/}"
DIR="$CLONE/$APATH"
[ "${1:-}" = --dir ] && { echo "$DIR"; exit 0; }

export GIT_TERMINAL_PROMPT=0
GAME=${APATH%%/*}
if [ ! -d "$CLONE/.git" ]; then
  mkdir -p "$CACHE"
  git clone -q --depth 1 --filter=blob:none --sparse "https://github.com/$REPO.git" "$CLONE"
  git -C "$CLONE" sparse-checkout set --no-cone "/$APATH/" "/$GAME/MANIFEST.sha256"
else
  # add this module's path (another module of the same publisher may share the clone), then update
  git -C "$CLONE" sparse-checkout add "/$APATH/" "/$GAME/MANIFEST.sha256"
  git -C "$CLONE" fetch -q --depth 1 origin HEAD
  git -C "$CLONE" reset -q --hard FETCH_HEAD
fi
[ -d "$DIR" ] || { echo "no $APATH in $REPO"; exit 1; }
M="$CLONE/$GAME/MANIFEST.sha256"
if [ -f "$M" ]; then
  # check only the files of this path that the manifest lists (it may also list sources/, not checked out)
  ( cd "$CLONE/$GAME" && python3 - "$APATH" <<'PY'
import hashlib, os, sys
sub = sys.argv[1].split('/', 1)[1] if '/' in sys.argv[1] else ''
bad = n = 0
for line in open('MANIFEST.sha256', encoding='utf-8'):
    if not line.strip(): continue
    h, f = line.rstrip('\n').split(None, 1); f = f.lstrip('*').removeprefix('./')
    if sub and not f.startswith(sub + '/'): continue
    n += 1
    if not os.path.isfile(f) or hashlib.sha256(open(f, 'rb').read()).hexdigest() != h:
        bad += 1; print('MANIFEST MISMATCH:', f)
if bad: sys.exit(1)
print(f'manifest: {n} files match')
PY
  )
fi
echo "$DIR"
