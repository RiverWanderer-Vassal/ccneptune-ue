#!/bin/bash
# Copy cc-ue-core at a release tag into core/ (cc-ue-core docs/repo-standard.md, "Using core"). The game builds core/
# into its module and tests; bumping core is this one command plus the game's tests.
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
#   tools/sync-core.sh <tag, e.g. v0.1.1> [path to a cc-ue-core clone]   (default: ../cc-ue-core beside this repo)
# The clone is only read (its tags are fetched); core/ is replaced, and core/SYNCED_FROM.txt records the tag.
set -euo pipefail
TAG=${1:?usage: tools/sync-core.sh <tag> [cc-ue-core clone]}
ROOT=$(cd "$(dirname "$0")/.." && pwd); CORE=${2:-$ROOT/../cc-ue-core}
[ -d "$CORE/.git" ] || { echo "No cc-ue-core clone at $CORE (clone it beside this repo, or pass its path)"; exit 2; }
git -C "$CORE" fetch -q origin "refs/tags/$TAG:refs/tags/$TAG" 2>/dev/null || true
SHA=$(git -C "$CORE" rev-parse --verify --short "$TAG^{commit}")
TMP=$(mktemp -d); trap 'rm -rf "${TMP:?}"' EXIT
git -C "$CORE" archive "$TAG" engine/src ui/src vassal/src | tar -x -C "$TMP"
rm -rf "${ROOT:?}/core"; mkdir -p "$ROOT/core"
for d in engine/src ui/src vassal/src; do
  if [ -d "$TMP/$d" ]; then mkdir -p "$ROOT/core/$d"; cp -R "$TMP/$d/." "$ROOT/core/$d/"; fi
done
printf 'cc-ue-core %s (%s): engine/src, ui/src, vassal/src. Do not edit: change core, release it, then run tools/sync-core.sh.\n' "$TAG" "$SHA" > "$ROOT/core/SYNCED_FROM.txt"
cat "$ROOT/core/SYNCED_FROM.txt"
