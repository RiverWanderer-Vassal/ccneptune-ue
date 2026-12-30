#!/bin/bash
# Fails when this game's core/ differs from the cc-ue-core release tag named in core/SYNCED_FROM.txt: an edit made in
# the game's copy instead of in core, which the next tools/sync-core.sh would silently undo (cc-ue-core docs/repo-standard.md).
# Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
#   tools/core-drift-check.sh [path to a cc-ue-core clone]   (default: ../cc-ue-core beside this repo; else GitHub)
# GAME_ROOT names the game repo when the script is run from elsewhere (core's tools/align-repo.sh --check).
# If the tag can't be read it only warns, except under CI (CI set), where it fails: the check must not pass by not running.
set -euo pipefail
ROOT=${GAME_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}; CORE=${1:-$ROOT/../cc-ue-core}
F="$ROOT/core/SYNCED_FROM.txt"
[ -f "$F" ] || { echo "core-drift-check: no core/SYNCED_FROM.txt (run tools/sync-core.sh <tag>)"; exit 1; }
TAG=$(sed -nE 's/^cc-ue-core (v[^ ]+) .*/\1/p' "$F" | head -1)
[ -n "$TAG" ] || { echo "FAIL: core-drift-check: no tag in core/SYNCED_FROM.txt"; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "${tmp:?}"' EXIT
got=0
if [ -d "$CORE/.git" ]; then
  git -C "$CORE" fetch -q origin "refs/tags/$TAG:refs/tags/$TAG" 2>/dev/null || true
  git -C "$CORE" archive "$TAG" engine/src ui/src vassal/src 2>/dev/null | tar -x -C "$tmp" 2>/dev/null && got=1
fi
if [ $got = 0 ]; then
  rm -rf "${tmp:?}"/*
  if git clone -q --depth 1 --branch "$TAG" https://github.com/RiverWanderer-Vassal/cc-ue-core.git "$tmp/c" 2>/dev/null; then
    for d in engine ui vassal; do mkdir -p "$tmp/$d"; [ -d "$tmp/c/$d/src" ] && mv "$tmp/c/$d/src" "$tmp/$d/src"; done
    rm -rf "$tmp/c"; got=1
  fi
fi
if [ $got = 0 ]; then
  msg="core-drift-check: couldn't read cc-ue-core $TAG (no clone with that tag at $CORE, no GitHub)"
  if [ -n "${CI:-}" ]; then echo "FAIL: $msg"; exit 1; fi
  echo "WARNING: $msg; not checked"; exit 0
fi
bad=0
for d in engine/src ui/src vassal/src; do
  while IFS= read -r f; do
    if [ ! -f "$ROOT/core/$d/$f" ]; then echo "DRIFT: core/$d/$f is missing (cc-ue-core $TAG has it)"; bad=1
    elif ! cmp -s "$tmp/$d/$f" "$ROOT/core/$d/$f"; then echo "DRIFT: core/$d/$f differs from cc-ue-core $TAG"; bad=1; fi
  done < <([ -d "$tmp/$d" ] && cd "$tmp/$d" && find . -type f | sed 's|^\./||' | sort)
  while IFS= read -r f; do
    [ -f "$tmp/$d/$f" ] || { echo "DRIFT: core/$d/$f is not in cc-ue-core $TAG"; bad=1; }
  done < <([ -d "$ROOT/core/$d" ] && cd "$ROOT/core/$d" && find . -type f | sed 's|^\./||' | sort)
done
for x in "$ROOT"/core/*; do   # nothing in core/ but the three folders and SYNCED_FROM.txt
  case "$(basename "$x")" in engine|ui|vassal|SYNCED_FROM.txt) ;; *) echo "DRIFT: core/$(basename "$x") is not from cc-ue-core"; bad=1;; esac
done
if [ $bad = 1 ]; then
  echo "FAIL: core/ differs from cc-ue-core $TAG. Change core, release it, then run tools/sync-core.sh <tag>."
  exit 1
fi
echo "CORE OK: core/ matches cc-ue-core $TAG"
