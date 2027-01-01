#!/usr/bin/env python3
"""Checks this game against core's register of checkable standards (cc-ue-core docs/standards-register.md).

Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.
Run from the game's repository root (dev_build.sh and package.sh run it):
    python3 tools/standards_check.py            # fails (exit 1) on any item missing without an agreed exception
    python3 tools/standards_check.py --report   # lists every item, passed / excepted / missing / screen-only

The register is core/ui/src/ccue/standards/register.tsv (copied with core by tools/sync-core.sh). This game's agreed
exceptions are in standards-exceptions.txt at the repository root: one line each, "<item id> | <reason> | <Mark's words,
date>". An exception needs Mark's own words; a gap and an exception never look the same.

standards-owed.txt (one item id per line, "# ..." notes allowed) lists what the game has not caught up with yet. An owed
item is printed but does not fail the build; the list only shrinks: an owed item that now passes fails the build until
its line is removed, and a new gap (not owed, not excepted) always fails. So nothing already level can slip back.

Kinds of check (the register's third column):
  text <regex>         the game's English texts (tools/i18n/en.json values) must contain a match
  code <regex>         the game's own code (vassal/src, engine/src; not core/) must contain a match
  no-text <regex>      no English text the code uses may match (a banned word or form)
  no-code <regex>      the game's own code must not match
  ui-code / no-ui-code     the same, over vassal/src only (the Vassal side: the engine never touches Vassal, so its
                           reflection on its own classes, such as copying a game, is not a door into Vassal; v0.227.0)
  test-code / no-test-code the same, over the game's tests and checks (harness/, */test; v0.227.0)
  screen <path>        checked by the screen walk (tools/vassal-compat), not here: listed, never failed
"""
import json, os, re, sys

ROOT = os.getcwd()
REG = os.path.join(ROOT, 'core', 'ui', 'src', 'ccue', 'standards', 'register.tsv')
EXC = os.path.join(ROOT, 'standards-exceptions.txt')
OWED = os.path.join(ROOT, 'standards-owed.txt')


def load_register(path):
    items = []
    for n, line in enumerate(open(path, encoding='utf-8'), 1):
        line = line.rstrip('\n')
        if not line.strip() or line.startswith('#'):
            continue
        parts = line.split('\t')
        if len(parts) < 5:
            sys.exit(f'{path}:{n}: needs id, standard, kind, pattern, since (tab-separated)')
        iid, row, kind, pattern, since = parts[:5]
        games = parts[5].split(',') if len(parts) > 5 and parts[5].strip() else None
        items.append(dict(id=iid, row=row, kind=kind, pattern=pattern, since=since, games=games))
    return items


def load_exceptions(path):
    ex = {}
    if not os.path.exists(path):
        return ex
    for n, line in enumerate(open(path, encoding='utf-8'), 1):
        if not line.strip() or line.startswith('#'):
            continue
        parts = [p.strip() for p in line.split('|')]
        if len(parts) < 3 or not parts[2]:
            sys.exit(f'{path}:{n}: an exception needs "<id> | <reason> | <Mark\'s words, date>"')
        ex[parts[0]] = parts
    return ex


def load_owed(path):
    if not os.path.exists(path):
        return set()
    return {l.split('#')[0].strip() for l in open(path, encoding='utf-8') if l.split('#')[0].strip()}


def game_code(tops=('vassal/src', 'engine/src')):
    out = []
    for top in tops:
        for d, _, files in os.walk(os.path.join(ROOT, top)):
            for f in files:
                if f.endswith('.java'):
                    out.append(open(os.path.join(d, f), encoding='utf-8', errors='replace').read())
    return '\n'.join(out)


def test_tops():
    tops = ['harness']
    for top in ('engine', 'vassal', 'ui'):
        if os.path.isdir(os.path.join(ROOT, top, 'test')):
            tops.append(top + '/test')
    if os.path.isdir(os.path.join(ROOT, 'test')):
        tops.append('test')
    return tuple(tops)


def core_code():
    out = []
    for d, _, files in os.walk(os.path.join(ROOT, 'core')):
        for f in files:
            if f.endswith('.java'):
                out.append(open(os.path.join(d, f), encoding='utf-8', errors='replace').read())
    return '\n'.join(out)


def game_texts(code, used_only):
    """The English texts; for a banned-word check only those whose key the code names (whole key in quotes, or its
    prefix up to the last dot for keys built at run time), so a left-over text nobody shows is not a breach."""
    p = os.path.join(ROOT, 'tools', 'i18n', 'en.json')
    if not os.path.exists(p):
        return ''
    d = json.load(open(p, encoding='utf-8'))
    if not used_only:
        return '\n'.join(str(v) for v in d.values())
    out = []
    for k, v in d.items():
        if '"' + k + '"' in code or ('.' in k and '"' + k.rsplit('.', 1)[0] + '."' in code):
            out.append(str(v))
    return '\n'.join(out)


def game_name():
    for d in os.listdir(os.path.join(ROOT, 'vassal', 'src')):
        if d.endswith('ue'):
            return d   # ccnue, ccaue, ccmue, ccsbue, ccnepue
    return ''


def main():
    report = '--report' in sys.argv
    if not os.path.exists(REG):
        print('standards: core/ has no register yet (core before v0.163.0): nothing checked')
        return
    items, ex, owed = load_register(REG), load_exceptions(EXC), load_owed(OWED)
    code, me = game_code(), game_name()
    bodies = {'ui-code': None, 'test-code': None}
    allcode = code + '\n' + core_code()
    texts, used = game_texts(code, False), game_texts(allcode, True)
    missing, lines = [], []
    for it in items:
        if it['games'] and me not in it['games']:
            continue
        k, pat = it['kind'], it['pattern']
        if k == 'screen':
            state = 'screen'
        else:
            base = k[3:] if k.startswith('no-') else k
            if base in bodies:
                if bodies[base] is None:
                    bodies[base] = game_code(('vassal/src',) if base == 'ui-code' else test_tops())
                body = bodies[base]
            else:
                body = (used if k.startswith('no-') else texts) if k.endswith('text') else code
            found = re.search(pat, body, re.M) is not None
            ok = found if not k.startswith('no-') else not found
            state = 'passed' if ok else ('excepted' if it['id'] in ex else 'owed' if it['id'] in owed else 'MISSING')
            if ok and it['id'] in owed:
                state = 'LEVEL'
                missing.append(f"STANDARD {it['id']} now passes: remove it from standards-owed.txt")
        if state == 'owed':
            print(f"owed     {it['id']} ({it['row']})")
        if state == 'MISSING':
            what = ('banned, but found: ' if k.startswith('no-') else 'not found: ') + f'{k} /{pat}/'
            missing.append(f"STANDARD {it['id']} ({it['row']}, core {it['since']}): {what}")
        lines.append(f"{state:8} {it['id']:28} {it['row']}")
    ids = {it['id'] for it in items}
    stale = [i for i in ex if i not in ids] + [i for i in owed if i not in ids]
    if report:
        print('\n'.join(lines))
    for s in stale:
        print(f'{s} is not in the register: drop it from standards-exceptions.txt / standards-owed.txt')
    print('\n'.join(missing))
    n = lambda st: sum(1 for l in lines if l.startswith(st))
    print(f'standards: {len(lines)} items, {n("passed")} passed, {n("owed")} owed, {n("excepted")} excepted, '
          f'{n("screen")} for the screen walk, {len(missing)} failing')
    sys.exit(1 if missing else 0)


if __name__ == '__main__':
    main()
