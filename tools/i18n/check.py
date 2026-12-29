# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Check translations against en.json: same {n} placeholders, valid plural blocks, HTML tags kept, no stale keys.
Usage: python3 tools/i18n/check.py [lang ...]   (default: all ten). Exit 1 on any problem."""
import re, sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from i18nlib import LANGS, load

def args(s): return sorted(set(re.findall(r'\{(\d+)', s)))
def tags(s): return sorted(re.findall(r'</?[a-zA-Z][^>]*>', s))
PLURAL = re.compile(r'\{\d+\|([^{}]*(?:\{[^{}]*\}[^{}]*)*)\}')
en, bad = load('en'), 0
for lang in sys.argv[1:] or LANGS:
    tr, n = load(lang), 0
    cats_ok = {'pl': {'one', 'few', 'many'}, 'ja': set(), 'ko': set(), 'zh': set()}.get(lang, {'one'}) | {'other', 'zero'}
    for k, t in tr.items():
        if k not in en: print(lang, 'EXTRA', k); n += 1; continue
        v = en[k]
        if not isinstance(t, str) or not t.strip(): print(lang, 'EMPTY', k); n += 1; continue
        if args(v) != args(t): print(lang, 'ARGS', k, args(v), args(t)); n += 1
        for m in PLURAL.finditer(t):
            cats = set(o.split(':', 1)[0].strip() for o in m.group(1).split('|'))
            if 'other' not in cats: print(lang, 'PLURAL-no-other', k); n += 1
            if cats - cats_ok: print(lang, 'PLURAL-cats', k, sorted(cats - cats_ok)); n += 1
        if len(tags(v)) != len(tags(t)): print(lang, 'HTML', k); n += 1
    print(lang, 'problems:', n, '| translated %d of %d' % (len(tr), len(en)))
    bad += n
sys.exit(1 if bad else 0)
