# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Fail when a text a player can meet has no translation.
1. en.json is up to date with ccnepue_en.properties and core/ (else run sync.py).
2. Every key of en.json is in every language file, with a value.
3. Every key the game's own Java keeps an English fallback for ({ "key", "English" } tables in vassal/ and engine/) is in
   en.json. Keys no player meets go in fallback_exempt.txt (a line ending in * exempts a prefix).
4. No text is the name of a key (an English value written as "ui.privacy.kept" shows the raw key; Mark, 29 Dec 2026).
5. Every key core's Privacy window asks the game for (core docs/privacy.md: ui.privacy.*, ui.about.close) has a text.
Usage: python3 tools/i18n/check_coverage.py. Exit 1 on any problem."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from i18nlib import LANGS, build_english, core_fallbacks, load, D

en, bad = load('en'), 0
if en != build_english(): print('STALE en.json: run python3 tools/i18n/sync.py'); bad += 1
for l in LANGS:
    tr = load(l)
    for k in en:
        v = tr.get(k)
        if not isinstance(v, str) or not v.strip(): print('MISSING', l, k); bad += 1
exempt, prefixes = set(), []
p = os.path.join(D, 'fallback_exempt.txt')
for line in (open(p, encoding='utf-8') if os.path.isfile(p) else []):
    line = line.split('#')[0].strip()
    if line.endswith('*'): prefixes.append(line[:-1])
    elif line: exempt.add(line)
for top in ('vassal', 'engine'):
    for k in sorted(core_fallbacks(top)):
        if k in en or k in exempt or any(k.startswith(x) for x in prefixes): continue
        print('ENGLISH-ONLY', k, '(' + top + ')'); bad += 1
import re
for l in ['en'] + list(LANGS):
    tr = en if l == 'en' else load(l)
    for k, v in tr.items():
        if isinstance(v, str) and re.fullmatch(r'(ui|log|err|rule|prompt|setup|intro|about|kind|terrain|check)\.[A-Za-z0-9_.]+', v.strip()):
            print('KEY AS TEXT', l, k, '=', v); bad += 1
pn = os.path.join(os.path.dirname(D), '..', 'core', 'ui', 'src', 'ccue', 'ui', 'PrivacyNotice.java')
if os.path.isfile(pn):
    for k in sorted(set(re.findall(r'"((?:ui\.privacy|ui\.about)\.[A-Za-z0-9_.]*[A-Za-z0-9_])"', open(pn, encoding='utf-8').read()))):
        if k not in en: print('PRIVACY KEY MISSING', k); bad += 1
print('coverage problems:', bad, '(%d texts x %d languages)' % (len(en), len(LANGS)))
sys.exit(1 if bad else 0)
