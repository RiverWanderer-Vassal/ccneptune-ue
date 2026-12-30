#!/bin/bash
# Deliver finished build files into iCloud CCUE/<game> (cc-ue-core docs/workflow.md, "Delivering the .vmod" and
# "Build jobs: work outside iCloud, clean up"). Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it
# there, not here.
# Only the named files go into the folder, and nothing else is made there: each is written beside its old copy under a
# hidden name (.<name>.new), checked by md5, and renamed over it (a running Vassal keeps its open copy). The files it
# replaces move into <folder>/Previous. Nothing is ever deleted: a file already in Previous under the same name moves into
# Previous/replaced-<date>/; everything else in Previous (older replaced-<date> folders, other files) is left alone
# (Mark: "delete only files you created"; the coordinator, 30 Dec 2026).
# The old version stub (<Module>.txt or <Module>-v*.txt, named after the first file) goes into Previous with it; the
# new stub is written by the caller afterwards (each game's CLAUDE.md names it). A failure leaves no .new file behind.
# A source bundle (*.bundle) goes into <folder>/src, as each game's CLAUDE.md says (CCSB, 30 Dec 2026); its old copy
# still moves into <folder>/Previous.
# Usage: tools/deliver.sh <iCloud CCUE/<game> folder> <file>...   e.g.
#   tools/deliver.sh ~/Library/Mobile\ Documents/com~apple~CloudDocs/CCUE/CCA build/CCAncientsUltimate.vmod build/CCAncientsUltimate-Guide.md
set -uo pipefail
DEST=${1:?usage: deliver.sh <CCUE/<game> folder> <file>...}; shift
[ $# -gt 0 ] || { echo "DELIVER: no files named"; exit 2; }
case "$DEST" in *[Dd]ropbox*) echo "DELIVER: refusing Dropbox ($DEST): dev builds go to iCloud CCUE only"; exit 2;; esac
case "$DEST" in */CCUE/*) ;; *) echo "DELIVER: $DEST is not a CCUE/<game> folder"; exit 2;; esac
[ -d "$DEST" ] || { echo "DELIVER: no folder $DEST"; exit 2; }
for f in "$@"; do [ -f "$f" ] || { echo "DELIVER: no file $f"; exit 2; }; done
dir() { case "$1" in *.bundle) mkdir -p "$DEST/src"; echo "$DEST/src";; *) echo "$DEST";; esac; }
md5of() { if command -v md5 >/dev/null; then md5 -q "$1"; else md5sum "$1" | cut -d' ' -f1; fi; }
NEW=()
cleanup() { for n in "${NEW[@]:-}"; do [ -n "$n" ] && rm -f "$n"; done; }
trap cleanup EXIT; trap 'exit 130' INT; trap 'exit 143' TERM HUP
for f in "$@"; do   # write and check every file before any rename
  n="$(dir "$f")/.$(basename "$f").new"; NEW+=("$n")
  cp "$f" "$n" || { echo "DELIVER FAILED: could not write $n"; exit 1; }
  [ "$(md5of "$f")" = "$(md5of "$n")" ] || { echo "DELIVER FAILED: $n does not match $f"; exit 1; }
done
mkdir -p "$DEST/Previous"
STAMP=$(date +%Y-%m-%d-%H%M%S)
aside() {   # a file already in Previous under this name: into Previous/replaced-<date>/ (never deleted)
  local old="$DEST/Previous/$1"
  [ -e "$old" ] || return 0
  mkdir -p "$DEST/Previous/replaced-$STAMP"; mv "$old" "$DEST/Previous/replaced-$STAMP/$1"
}
to_previous() { local b; b=$(basename "$1"); aside "$b"; mv "$1" "$DEST/Previous/$b"; }
for f in "$@"; do b=$(basename "$f"); d=$(dir "$f"); [ -f "$d/$b" ] && to_previous "$d/$b"; done
STEM=$(basename "$1"); STEM=${STEM%.*}   # the old build's version stub goes with it (<Module>.txt or <Module>-v<X.Y.Z>.txt)
for t in "$DEST/$STEM.txt" "$DEST/$STEM"-v*.txt; do [ -f "$t" ] && to_previous "$t"; done
for f in "$@"; do
  b=$(basename "$f"); d=$(dir "$f"); mv -f "$d/.$b.new" "$d/$b" || { echo "DELIVER FAILED: could not rename .$b.new"; exit 1; }
  r=$b; [ "$d" = "$DEST" ] || r="src/$b"; echo "DELIVERED $r $(md5of "$d/$b") $(wc -c < "$d/$b" | tr -d ' ') bytes"
done
NEW=()
