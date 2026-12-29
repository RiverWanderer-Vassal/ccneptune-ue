# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Bring tools/i18n up to date with the English: run after ccnepue_en.properties or core/ changes.

  python3 tools/i18n/sync.py [--ccn <ccnapoleonics-ue clone>] [--dry-run]

1. Rebuilds en.json (the game's English bundle plus the core fallbacks it doesn't override).
2. Compares it with the en.json the translations were made from: a key whose English CHANGED loses its translations
   (the module shows English until it is translated again, never a stale meaning); removed keys are dropped.
3. With --ccn, a new or changed key whose English is word for word a CCN text gets CCN's translation (same key first,
   then the same text under any key). Check those that name a battle or a game (e.g. "CCN · Talavera").
4. Lists what is left to translate (todo.json: key -> English), then write_props.py builds the bundles."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from i18nlib import LANGS, build_english, load, save, D

args = sys.argv[1:]
dry = '--dry-run' in args
ccn = args[args.index('--ccn') + 1] if '--ccn' in args else None
old, new = load('en'), build_english()
changed = [k for k in new if k in old and old[k] != new[k]]
removed = [k for k in old if k not in new]
added = [k for k in new if k not in old]
tr = {l: load(l) for l in LANGS}
for l in LANGS:
    for k in changed + removed: tr[l].pop(k, None)
    for k in list(tr[l]):
        if k not in new: tr[l].pop(k)
reused = 0
if ccn:
    C = os.path.join(ccn, 'tools', 'i18n')
    cen = json.load(open(os.path.join(C, 'en.json'), encoding='utf-8'))
    ctr = {l: json.load(open(os.path.join(C, l + '.json'), encoding='utf-8')) for l in LANGS}
    bytext = {}
    for k, v in cen.items(): bytext.setdefault(v, k)
    for k in new:
        if all(k in tr[l] for l in LANGS): continue
        src = k if cen.get(k) == new[k] else bytext.get(new[k])
        if not src: continue
        for l in LANGS:
            if k not in tr[l] and src in ctr[l]: tr[l][k] = ctr[l][src]
        reused += 1
todo = {k: v for k, v in new.items() if any(k not in tr[l] for l in LANGS)}
print('English: %d texts (%d new, %d changed, %d removed); reused from CCN: %d; left to translate: %d'
      % (len(new), len(added), len(changed), len(removed), reused, len(todo)))
for k in changed: print('  changed:', k)
if not dry:
    save('en', new)
    for l in LANGS: save(l, tr[l])
    if todo: save('todo', todo)
    elif os.path.exists(os.path.join(D, 'todo.json')): os.remove(os.path.join(D, 'todo.json'))
