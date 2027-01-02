# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Build the module's art folder from the Neptune v5 module (CC_Neptune_v5.vmod).

python3 -I tools/build_art.py <v5 module unpacked dir> <out dir (art/)>

Every file is copied byte for byte (no resizing or re-encoding; Mark's no-quality-loss rule). Unit and leader art named in
the scenarios with "_" for spaces ("East_Medium") is copied under that name. art/ is git-ignored: art is never stored in
git. The card pictures' source is still to be found before release (NEP.Q30).
"""
import os, re, shutil, sys

src, out = sys.argv[1], sys.argv[2]
images, sounds = os.path.join(src, 'images'), os.path.join(src, 'sounds')
here = os.path.dirname(os.path.abspath(__file__))
scen = os.path.join(here, '..', 'engine', 'src', 'ccnepue', 'scenarios')
os.makedirs(out, exist_ok=True)

want = {'ccn_map_hq.png': None, 'box-cover.jpg': None, 'titlescreen.gif': None,
        'terrain-hill.png': None, 'terrain-brokenground.png': None,
        'dice-light.png': None, 'dice-medium.png': None, 'dice-heavy.png': None, 'ram die.png': None,
        'dice-banner.png': None, 'dice-sword.png': None, 'banner.png': 'dice-banner.png',
        'Naval Chart.png': None, 'Crew chart.png': None, 'Command_card_back.png': None,
        'Marine.png': None, 'Transport.png': None}
for f in os.listdir(images):
    if f.startswith(('CC_', 'CC-')): want[f] = None
for f in os.listdir(scen):
    if not f.endswith('.txt'): continue
    for line in open(os.path.join(scen, f), encoding='utf-8'):
        if line.startswith(('unit:', 'leader:')):
            for a in re.findall(r'\bart=(\S+)', line): want[a + '.png'] = a.replace('_', ' ') + '.png'
missing = []
for name, srcname in sorted(want.items()):
    p = os.path.join(images, srcname or name)
    if os.path.exists(p): shutil.copy2(p, os.path.join(out, name))
    else: missing.append(srcname or name)
for f in ('roll_dice.mp3', 'shuffle.mp3', 'flip.mp3', 'move_foot.mp3'):
    p = os.path.join(sounds, f)
    if os.path.exists(p): shutil.copy2(p, os.path.join(out, f))
print('%d files in %s' % (len(os.listdir(out)), out))
if missing: print('missing:', missing)
