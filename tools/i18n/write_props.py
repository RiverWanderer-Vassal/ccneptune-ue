# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Write each language's JSON as engine/src/ccnepue/i18n/ccnepue_<lang>.properties (UTF-8, as ccnepue.engine.Text reads it).
Usage: python3 tools/i18n/write_props.py [lang ...]   (default: all ten). The English bundle is never written here."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from i18nlib import LANGS, PKG, ROOT, load

def esc_key(k): return k.replace('\\', '\\\\').replace(':', '\\:').replace('=', '\\=').replace(' ', '\\ ')
def esc(v):
    v = v.replace('\\', '\\\\').replace('\n', '\\n').replace('\t', '\\t')
    return '\\' + v if v.startswith(' ') else v

for lang in sys.argv[1:] or LANGS:
    d = load(lang)
    out = os.path.join(ROOT, 'engine', 'src', PKG, 'i18n', '%s_%s.properties' % (PKG, lang))
    groups = {}
    for k in sorted(d): groups.setdefault(k.split('.')[0], []).append(k)
    with open(out, 'w', encoding='utf-8') as f:
        f.write('# Neptune UE text: %s. UTF-8. Written by tools/i18n/write_props.py from tools/i18n/%s.json: edit the JSON, not this file.\n' % (lang, lang))
        f.write('# Template syntax: see ccnepue.engine.Text. Texts missing here show in English.\n')
        f.write('# DRAFT translation (Claude) for community review. Corrections: copy this file to your Vassal folder\n'
                '# (ccnepue/ccnepue_%s.properties) and edit it; the module uses your copy over its own.\n' % lang)
        for g in groups:
            f.write('\n# --- %s\n' % g)
            for k in groups[g]: f.write('%s=%s\n' % (esc_key(k), esc(d[k])))
    print(os.path.relpath(out, ROOT), len(d))
