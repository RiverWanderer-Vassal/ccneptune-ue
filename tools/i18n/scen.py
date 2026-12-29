#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Scenario text in the module's languages. The scenarios are Mark McGilchrist's text, so their translations live with them in the
private art repo (art-gmt cc-neptune/art/i18n/<lang>.scen.json, fetched into tools/i18n/scen/ by tools/get-scenarios.sh) and
the bundles built from them (engine/src/ccnepue/i18n/ccnepue_scen_<lang>.properties) are git-ignored.

Keys (ccnepue.engine.Text.scenarioPart/scenarioText and ScenarioBrowser.army): scen.<code>.name, scen.<code>.date,
scen.<code>.rule.N (1-based), scen.<code>.label.<col>,<row>, army.<side name as the browser shows it>.

  python3 tools/i18n/scen.py en [out.json]   the English of every key, read from engine/src/ccnepue/scenarios
  python3 tools/i18n/scen.py check [dir]     each <lang>.scen.json in dir (default tools/i18n/scen) against the English:
                                             a key whose English changed, or that the scenarios no longer have, is a problem;
                                             untranslated keys are listed as a count (they show in English)
  python3 tools/i18n/scen.py write [dir]     write the ten ccnepue_scen_<lang>.properties
"""
import glob, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', '..')
SCEN = os.path.join(ROOT, 'engine', 'src', 'ccnepue', 'scenarios')
LANGS = ['da', 'de', 'es', 'fr', 'it', 'ja', 'ko', 'nl', 'pl', 'zh']


def english():
    out = {}
    for f in sorted(glob.glob(os.path.join(SCEN, '*.txt'))):
        if f.endswith('.notes.txt'): continue
        code, rules, lines = None, 0, open(f, encoding='utf-8').read().splitlines()
        for ln in lines:
            if ln.startswith('code:'): code = ln[5:].strip()
        if not code: continue
        for ln in lines:
            ln = ln.strip()
            if not ln or ln.startswith('#') or ':' not in ln: continue
            k, v = ln.split(':', 1); k, v = k.strip(), v.strip()
            if k in ('name', 'date') and v: out['scen.%s.%s' % (code, k)] = v
            elif k == 'rule': rules += 1; out['scen.%s.rule.%d' % (code, rules)] = v
            elif k == 'label':
                h, name = v.split(' ', 1); c, r = (int(x) for x in h.split(','))
                out['scen.%s.label.%d,%d' % (code, c, r)] = name.strip()
            elif k == 'side':
                w = v.split()
                if len(w) > 1: out['army.' + w[1].replace('_', ' ')] = w[1].replace('_', ' ')
    return out


def load(d, lang):
    p = os.path.join(d, lang + '.scen.json')
    return json.load(open(p, encoding='utf-8')) if os.path.isfile(p) else None


ROMAN = {'I': '1', 'II': '2', 'III': '3', 'IV': '4', 'V': '5', 'VI': '6', 'VII': '7', 'VIII': '8', 'IX': '9', 'X': '10'}
def numbers(v):   # digits, and Roman numerals as some languages write ordinals (pl "II Ramla" for "2nd Ramla")
    return set(re.findall(r'\d+', v)) | {ROMAN[r] for r in re.findall(r'\b[IVX]+\b', v) if r in ROMAN}


def check(d):
    en = english(); bad = 0
    ref = load(d, 'en') or {}
    for k, v in en.items():
        if k in ref and ref[k] != v: print('ENGLISH CHANGED', k); bad += 1
    for lang in LANGS:
        t = load(d, lang)
        if t is None: print(lang, 'no file'); continue
        for k, v in t.items():
            if k not in en: print('GONE', lang, k); bad += 1
            elif ref.get(k) != en[k]: print('STALE', lang, k); bad += 1
            elif not isinstance(v, str) or not v.strip(): print('EMPTY', lang, k); bad += 1
            elif set(re.findall(r'\d+(?![0-9]|st\b|nd\b|rd\b|th\b)', en[k])) - numbers(v) and lang not in ('ja', 'ko', 'zh'):
                print('NUMBER', lang, k, '|', en[k], '|', v); bad += 1
        print(lang, 'translated %d of %d' % (sum(1 for k in en if k in t), len(en)))
    print('scenario text problems:', bad)
    return bad


def esc_key(k): return re.sub(r'([ :=#!\\])', r'\\\1', k)
def esc_val(v):
    v = v.replace('\\', '\\\\').replace('\n', '\\n')
    return '\\' + v if v.startswith(' ') else v


def write(d):
    en = english(); ref = load(d, 'en') or {}
    for lang in LANGS:
        t = load(d, lang) or {}
        keep = {k: v for k, v in t.items() if k in en and ref.get(k) == en[k]}
        out = os.path.join(ROOT, 'engine', 'src', 'ccnepue', 'i18n', 'ccnepue_scen_%s.properties' % lang)
        with open(out, 'w', encoding='utf-8') as f:
            f.write('# CCA UE scenario text: %s. UTF-8. Built by tools/i18n/scen.py from the private art repo: not for this public repo.\n' % lang)
            for k in sorted(keep): f.write('%s=%s\n' % (esc_key(k), esc_val(keep[k])))
        print(out, len(keep))


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else ''
    if cmd == 'en':
        s = json.dumps(english(), ensure_ascii=False, indent=1, sort_keys=True) + '\n'
        if len(sys.argv) > 2: open(sys.argv[2], 'w', encoding='utf-8').write(s)
        else: sys.stdout.write(s)
    elif cmd == 'check': sys.exit(1 if check(sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, 'scen')) else 0)
    elif cmd == 'write': write(sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, 'scen'))
    else: sys.exit(__doc__)
