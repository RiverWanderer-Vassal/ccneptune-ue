# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Sources for the "using the module" AI notebook (Help > Ask AI > Ask about using this module; as CCN, Mark 18 Dec 2026).

python3 -I tools/ai_module_sources.py <CCNeptuneUltimate-Guide.md> <out folder>

Writes three files to add to the notebook (Gemini Notebook, formerly NotebookLM), replacing the old ones after each release:
  1-the-module.md          Part 1 of the release guide: what the module is, editions, what is new, what it holds
  2-menus-and-messages.md  every menu item, button, tooltip, prompt and message the module shows, in English
  3-changelog.txt          the module's change log: what each feature does and when it came
Only the module's own words: no GMT rule text (that is the rules notebook's) and no code.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
guide, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
HEAD = ('Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. '
        'This file is a source for the "using the module" notebook: questions about the module itself (menus, '
        'buttons, options, online play, the computer player, films and reports). Questions about the game\'s rules '
        'belong to the rules notebook.\n\n')

def strip(s):
    return re.sub(r'\s+', ' ', re.sub(r'<[^>]+>', '', s)).strip()

g = open(guide, encoding='utf-8').read()
part1 = g.split('\n## Part 2.')[0]
open(os.path.join(out, '1-the-module.md'), 'w', encoding='utf-8').write(HEAD + part1.strip() + '\n')

d = json.load(open(os.path.join(ROOT, 'tools/i18n/en.json'), encoding='utf-8'))
groups = {}
for k, v in d.items():
    fam = k.split('.')[0] + ('.' + k.split('.')[1] if k.count('.') > 1 else '')
    groups.setdefault(fam, []).append((k, strip(v)))
lines = ['# Every menu item, button, tooltip, prompt and message of the module (English)\n',
         'Each line is the text the module shows, with its internal key in brackets; keys that share a beginning belong to '
         'the same window or feature ("ui." the windows and menus, "prompt." the questions in play, "log." the battle '
         'log, "setup." Quick setup). {0}, {1}... stand for names and numbers filled in during play.\n']
for fam in groups:
    lines.append('\n## %s\n' % fam)
    lines += ['- %s [%s]' % (v, k) for k, v in groups[fam] if v]
open(os.path.join(out, '2-menus-and-messages.md'), 'w', encoding='utf-8').write(HEAD + '\n'.join(lines) + '\n')

cl = open(os.path.join(ROOT, 'module/CHANGELOG.txt'), encoding='utf-8').read()
open(os.path.join(out, '3-changelog.txt'), 'w', encoding='utf-8').write(HEAD + cl)
for f in sorted(os.listdir(out)): print(f, os.path.getsize(os.path.join(out, f)))
