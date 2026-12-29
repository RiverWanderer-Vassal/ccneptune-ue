# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Shared helpers for the translation tools: read .properties files, collect core's English fallbacks, build en.json."""
import glob, json, os, re
D = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(D, '..', '..'))
PKG = 'ccnepue'
LANGS = ['da', 'de', 'es', 'fr', 'it', 'ja', 'ko', 'nl', 'pl', 'zh']
EN_PROPS = os.path.join(ROOT, 'engine', 'src', PKG, 'i18n', PKG + '_en.properties')
# Core windows Neptune players never meet, or that stay English by design (issue reports are managed in English).
CORE_SKIP = ('AlphaAccess', 'TranslationReport')

def _unesc(v):
    out, i = [], 0
    while i < len(v):
        c = v[i]
        if c == '\\' and i + 1 < len(v):
            n = v[i + 1]
            if n == 'u' and re.match(r'[0-9a-fA-F]{4}', v[i + 2:i + 6]): out.append(chr(int(v[i + 2:i + 6], 16))); i += 6; continue
            out.append({'n': '\n', 't': '\t', 'r': '\r', 'f': '\f'}.get(n, n)); i += 2; continue
        out.append(c); i += 1
    return ''.join(out)

def props(path):
    """A .properties file as a dict (UTF-8, continuations and escapes as java.util.Properties reads them)."""
    d, buf, logical = {}, '', []
    for line in open(path, encoding='utf-8').read().split('\n'):
        s = line.lstrip()
        if not buf and (not s or s[0] in '#!'): continue
        m = re.search(r'(\\+)$', s)
        if m and len(m.group(1)) % 2 == 1: buf += s[:-1]; continue
        logical.append(buf + s); buf = ''
    for s in logical:
        m = re.match(r'((?:\\.|[^=:\s\\])+)\s*[=:]?\s*(.*)$', s, re.S)
        d[_unesc(m.group(1))] = _unesc(m.group(2))
    return d

PAIR = re.compile(r'\{\s*"([a-z][A-Za-z0-9]*(?:\.[A-Za-z0-9_]+)+)"\s*,\s*"((?:\\.|[^"\\])*)"')

def core_fallbacks(top='core'):
    """Every { "key", "English" } pair in the Java under top/ (core asks the game's text first, then uses this English)."""
    out = {}
    for f in sorted(glob.glob(os.path.join(ROOT, top, '**', '*.java'), recursive=True)):
        if os.sep + 'test' + os.sep in f or any(s in f for s in CORE_SKIP): continue
        src = open(f, encoding='utf-8').read()
        for m in PAIR.finditer(src):
            rest = src[m.start(2) - 1:]
            mm = re.match(r'"((?:\\.|[^"\\])*)"(\s*\+\s*"((?:\\.|[^"\\])*)")*', rest)
            v = json.loads('"' + ''.join(re.findall(r'"((?:\\.|[^"\\])*)"', mm.group(0))) + '"', strict=False)
            out.setdefault(m.group(1), v)
    return out

def message_format_to_text(v):
    """Core's English is java.text.MessageFormat; the game's bundles use ccnepue.engine.Text syntax."""
    v = re.sub(r"\{(\d+),choice,0#([^|]*)\|1#([^|]*)\|1<([^}]*)\}",
               lambda m: '{%s|zero:%s|one:%s|other:%s}' % (m.group(1), m.group(2), m.group(3).replace('1', '#', 1),
                                                           m.group(4).replace('{%s}' % m.group(1), '#')), v)
    return v.replace("''", "'")

def build_english():
    """The English every translation is made from: the game's bundle plus core's fallbacks it doesn't override."""
    en = props(EN_PROPS)
    for k, v in core_fallbacks().items():
        if k not in en: en[k] = message_format_to_text(v)
    return en

def load(name):
    p = os.path.join(D, name + '.json')
    return json.load(open(p, encoding='utf-8')) if os.path.isfile(p) else {}

def save(name, d):
    with open(os.path.join(D, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(d, f, ensure_ascii=False, indent=1, sort_keys=True); f.write('\n')
