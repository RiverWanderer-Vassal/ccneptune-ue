# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Convert the naval scenarios of the Neptune v5 VASSAL module (CC_Neptune_v5.vmod) into CCNep UE scenario text.

python3 -I tools/scen/v5_to_ue.py <unpacked v5 module dir> <out dir (engine/src/ccnepue/scenarios)>

Positions come from the v5 saves: the v5 board is the CCA layout at 11 rows (odd rows 13 hexes, even rows 12 offset half a
hex right; hexes 133.5 px wide, rows 115.5 px apart). Units, leaders, islands (Hill tiles) and shoals (Broken Ground) are
read from the saves; attached transports (Transport pieces stacked on a ship) become the ship's "transport" flag
(rules spec NEP.Q8). The War Council and special rules come from the designer's 2020 posts on commandsandcolors.net
(Ancients forum, topic 1609); what they do not give is left as a "# TODO" line for Mark (rules spec NEP.Q28).
"""
import os, re, sys, zipfile

SCEN = [
    # file, code, name, date
    ('ARGINUSAE (406 BC).vsav', 'N01', 'Arginusae', '406 BC'),
    ('ECNOMUS (256BC).vsav', 'N02', 'Ecnomus', '256 BC'),
    # Drepana (N03) and Salamis (N04) are left out (Mark, 12 Nov 2026) until their War Council is found:
    # ('DREPANA (249BC).vsav', 'N03', 'Drepana', '249 BC'),
    # ('SALAMIS (306 BC).vsav', 'N04', 'Salamis', '306 BC'),
    ('ACTIUM (31 BC).vsav', 'N05', 'Actium', '31 BC'),
]
# From the 2020 posts (Mark-McG); TOP = the v5 "East" (tan) side, BOTTOM = "West" (purple). Leader counts per side match.
WAR_COUNCIL = {
    'N01': dict(top='Peloponnesian', bottom='Athenian', top_cards=4, bottom_cards=4, first='TOP', banners=6,
                top_cmd='Callicratidas', bottom_cmd=None, rules=['Islands on I6, I7 and I8.']),
    'N02': dict(top='Carthaginian', bottom='Roman', top_cards=5, bottom_cards=5, first='TOP', banners=10,
                top_cmd='Hamilcar', bottom_cmd='Regulus', corvus='BOTTOM:MS',
                rules=['All Roman Medium Ships have a Corvus.', 'Roman transports are towed (attached to their ship).',
                       'A ship towing a transport has 1 less MP and cannot ram.'],
                options=['TOWING_SLOW']),   # Mark, 12 Nov 2026: the post's -1 MP stands; detaching: set-up only (NEP.Q8)
    'N05': dict(top='Antonian', bottom='Octavian', top_cards=3, bottom_cards=4, first='TOP', banners=5,
                top_cmd='Antony', bottom_cmd='Agrippa',
                rules=['The Antonians gain 1 banner for each leader that exits from the Octavian edge. To exit, a unit must '
                       'start on the baseline, be ordered, and move off.'],
                exit='TOP leaders'),
}
UNIT = {'Light Galley': 'LS', 'Medium Galley': 'MS', 'Heavy Galley': 'HS', 'Heavy Ship': 'HS', 'Super Heavy Ship': 'SHS'}


def decode(path):
    d = zipfile.ZipFile(path).read('savedGame').decode('latin1')
    if d.startswith('!VCSK'):
        k = int(d[5:7], 16); h = d[7:]
        d = bytes(int(h[i:i + 2], 16) ^ k for i in range(0, len(h) - 1, 2)).decode('utf-8', 'replace')
    return d


def pieces(path):
    out = []
    for c in decode(path).split('\x1b'):
        if not c.startswith('+/'):
            continue
        tm = re.search(r'piece;[^;]*;[^;]*;([^;\t/]*);([^\t/]*)', c)
        mm = re.search(r'\t(Main Map);(-?\d+);(-?\d+)', c)
        if not tm or not mm:
            continue
        out.append((tm.group(2).strip(), tm.group(1), int(mm.group(2)), int(mm.group(3)), c))
    return out


def hexof(x, y):
    r = round((y - 30) / 115.5)
    c = round((x - 97) / 133.5) + 1 if r % 2 == 1 else round((x - 164) / 133.5) + 1
    if not (1 <= r <= 11 and 1 <= c <= (13 if r % 2 else 12)):
        return None
    return '%d,%d' % (c, r)


def convert(src, out):
    os.makedirs(out, exist_ok=True)
    cat = ['code\tname\tdate\tready']
    for f, code, name, date in SCEN:
        wc = WAR_COUNCIL.get(code)
        units, leaders, terrain, todo, seen = [], [], {'HILL': [], 'BROKEN': []}, [], {}
        transports = []
        for n, img, x, y, raw in pieces(os.path.join(src, f)):
            h = hexof(x, y)
            if h is None:
                continue
            if n == 'Hill': terrain['HILL'].append(h); continue
            if n == 'Broken Ground': terrain['BROKEN'].append(h); continue
            if n == 'Transport': transports.append(h); continue
            m = re.match(r'(East|West) (.*)', n)
            if not m:
                continue
            side = 'TOP' if m.group(1) == 'East' else 'BOTTOM'
            art = os.path.splitext(img)[0]
            if m.group(2) == 'Leader':
                leaders.append((side, h, art)); continue
            kind = UNIT.get(m.group(2))
            if kind is None:
                todo.append('unknown piece %s at %s' % (n, h)); continue
            if h in seen:
                todo.append('two units at %s' % h)
            seen[h] = len(units)
            units.append([side, kind, h, art, []])
        for h in transports:
            if h in seen: units[seen[h]][4].append('transport')
            else: todo.append('lone transport at %s (not converted)' % h)
        if wc and wc.get('corvus'):
            cs, ck = wc['corvus'].split(':')
            for u in units:
                if u[0] == cs and u[1] == ck: u[4].append('corvus')
        lines = ['code: ' + code, 'collection: Neptune', 'name: ' + name, 'date: ' + date,
                 'designer: Mark McGilchrist', 'official: no', 'board: 13 11']
        if wc:
            lines.append('banners: %d' % wc['banners'])
            for s in ('top', 'bottom'):
                S = s.upper()
                parts = ['side:', S, wc[s].replace(' ', '_'), 'cards=%d' % wc[s + '_cards']]
                if wc['first'] == S: parts.append('first')
                if wc.get(s + '_cmd'): parts.append('commander=' + wc[s + '_cmd'])
                parts += ['colour=' + ('tan' if S == 'TOP' else 'purple'), 'art=' + ('East' if S == 'TOP' else 'West')]
                lines.append(' '.join(parts))
        else:
            lines += ['banners: 6', 'side: TOP East cards=4 first colour=tan art=East',
                      'side: BOTTOM West cards=4 colour=purple art=West',
                      '# TODO War Council (side names, Command cards, first player, banners) and special rules: not in the 2020 posts']
        for t, hs in terrain.items():
            if hs: lines.append('terrain: %s %s' % (t, ' '.join(hs)))
        for side, kind, h, art, flags in units:
            lines.append('unit: %s %s %s art=%s%s' % (side, kind, h, art.replace(' ', '_'), ''.join(' ' + x for x in flags)))
        count = {'TOP': 0, 'BOTTOM': 0}
        for side, h, art in leaders:   # the v5 leaders carry no names: "<side> Leader n" (names are not matched to hexes)
            count[side] += 1
            sname = (wc[side.lower()] if wc else ('East' if side == 'TOP' else 'West')).replace(' ', '_')
            lines.append('leader: %s %s_Leader_%d %s art=%s' % (side, sname, count[side], h, art.replace(' ', '_')))
        if wc and wc.get('exit') == 'TOP leaders':   # a ship carrying a leader, ordered, starting on the Octavian edge, moves off
            lines.append('exit: TOP flagships start banners=1 LEFT,CENTER,RIGHT')
        if (wc or {}).get('options'):
            lines.append('option: ' + ' '.join(wc['options']))
        for r in (wc or {}).get('rules', []):
            lines.append('rule: ' + r)
        for t in todo + (wc or {}).get('todo', []):
            lines.append('# TODO ' + t)
        lines.append('# NOTE no crew, equipment, Masts/Sails or wind in the v5 set-up: none set (NEP.Q28; Mark to check)')
        open(os.path.join(out, code + '.txt'), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
        ready = not todo and not (wc or {}).get('todo') and wc is not None
        cat.append('%s\t%s\t%s\t%s' % (code, name, date, 'yes' if ready else 'no'))
        print(code, name, len(units), 'units', len(leaders), 'leaders', {k: len(v) for k, v in terrain.items()}, len(todo), 'todo')
    open(os.path.join(out, 'catalogue.tsv'), 'w', encoding='utf-8').write('\n'.join(cat) + '\n')


if __name__ == '__main__':
    convert(sys.argv[1], sys.argv[2])
