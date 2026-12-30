#!/usr/bin/env python3
"""Write a UE module's release guide: the module description and the reuse guide (cc-ue-core docs/release-guide.md).

Mark, 24 Nov 2026: "the release package should include module description and enough information for a person - or AI -
to re-use the materials, approach, design and coding elements in any other C&C module or modules more generally."
Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here.

  python3 -I tools/release_guide.py <version> [--out FILE] [--vmod FILE] [--core PATH]

Everything that can come from the source does, so the guide is as current as the build:
  module/moduledata, CHANGELOG.txt, CREDITS*.txt     name, description, this version's changes, credits
  module/DESCRIPTION.md (optional, the game's own)   what the module is, in the game's words (else README's first part)
  tools/package.sh header                            the editions (full, Guest, public ...)
  the built .vmod (or art/)                          the materials: images and sounds by family, i18n, scenarios
  engine/ vassal/ harness/ core/ (.java)             every class with its first javadoc sentence; core seams used
  docs/*.md, tools/*                                 design notes and build tools, each with its own first line
  ../cc-ue-core/docs (when beside the repo)          the core standards headings; else the copy below
  tools/release_guide_core.md                        core's hand-written part: approach, reuse steps, rights
Default output: build/<Module>-Guide.md (delivered beside <Module>.vmod; see cc-ue-core docs/workflow.md).
"""
import argparse, collections, datetime, os, re, sys, zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
ap = argparse.ArgumentParser()
ap.add_argument('version'); ap.add_argument('--out'); ap.add_argument('--vmod'); ap.add_argument('--core')
A = ap.parse_args()


def rd(*p, default=''):
    f = os.path.join(ROOT, *p)
    try:
        with open(f, encoding='utf-8', errors='replace') as h: return h.read()
    except OSError: return default


def tag(xml, t):
    m = re.search(r'<%s>([^<]*)</%s>' % (t, t), xml)
    return (m.group(1) if m else '').replace('&amp;', '&')


def first_sentence(s, limit=220):
    s = re.sub(r'\s+', ' ', re.sub(r'\{@\w+ ([^}]*)\}', r'\1', re.sub(r'<[^>]+>', '', s))).strip()
    m = re.search(r'^(.+?[.!?])(\s|$)', s)
    s = m.group(1) if m else s
    return s if len(s) <= limit else s[:limit - 1].rstrip() + '…'


def cell(s): return s.replace('|', '\\|')


md = rd('module', 'moduledata')
NAME = tag(md, 'name') or os.path.basename(ROOT)
DESC = tag(md, 'description')
PKG = next((d for d in sorted(os.listdir(os.path.join(ROOT, 'engine', 'src'))) if d != 'ccue'), '?') if os.path.isdir(os.path.join(ROOT, 'engine', 'src')) else '?'
pk = re.search(r'^OUT=(\S+)\.vmod', rd('tools', 'package.sh'), re.M)
MODULE = pk.group(1) if pk else re.sub(r'\W', '', NAME)
CORE_TAG = rd('core', 'SYNCED_FROM.txt').strip()
OUT = A.out or os.path.join(ROOT, 'build', MODULE + '-Guide.md')
VMOD = A.vmod or os.path.join(ROOT, 'build', MODULE + '.vmod')
CORE_CLONE = A.core or os.path.join(ROOT, '..', 'cc-ue-core')
L = []
w = L.append

# ---------------------------------------------------------------- Part 1: the module
w('# %s %s: module description and reuse guide' % (NAME, A.version))
w('')
w('Generated from the source at packaging (%s, %s). It travels with the release: `%s.vmod`, its Guest/public builds, the '
  'version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.'
  % (datetime.date.today().strftime('%-d %b %Y'), CORE_TAG.split(':')[0] if CORE_TAG else 'no core', MODULE))
w('')
w('## Part 1. The module')
w('')
w('- **Name:** %s (in the Vassal library; outside Vassal, "%s for Vassal")' % (NAME, NAME))
w('- **Version:** %s; **library description:** %s' % (A.version, DESC))
w('- **Vassal:** written for %s and later; package `%s` (game) on `ccue` (shared core, %s)' % (tag(md, 'VassalVersion') or '3.8', PKG, CORE_TAG.split(':')[0] if CORE_TAG else 'none'))
w('')
own = rd('module', 'DESCRIPTION.md').strip()
if own:
    w(re.sub(r'^#+ .*\n', '', own, count=1).strip())
else:
    rm = rd('README.md')
    paras = [p.strip() for p in re.split(r'\n\s*\n', re.sub(r'<!--.*?-->', '', rm, flags=re.S)) if p.strip()]
    body = [p for p in paras if not p.startswith('#')][:1]
    if body: w(body[0])
w('')

# editions, from package.sh's header comment
hdr = []
for line in rd('tools', 'package.sh').splitlines()[1:]:
    if not line.startswith('#'): break
    hdr.append(line[1:].strip())
eds = []
for h in hdr:   # an edition line starts "tools/package.sh"; the indented lines after it continue it
    if re.match(r'tools/package\.sh\s', h): eds.append(h)
    elif eds and h: eds[-1] += ' ' + h
if eds:
    w('### Editions built from this source')
    for h in eds:
        toks = h.split(); n = 1   # the command: tools/package.sh and its arguments (<ver>, [version], --flags, V4|V5)
        while n < len(toks) and re.match(r'^(<[^>]*>|\[[^\]]*\]|--[\w-]+|[A-Z0-9|]+)$', toks[n]): n += 1
        cmd, what = ' '.join(toks[:n]), ' '.join(toks[n:])
        w('- `%s`: %s' % (cmd.strip(), first_sentence(what, 400)) if what else '- `%s`' % cmd.strip())
    w('')

# this version's change-log entry
cl = rd('module', 'CHANGELOG.txt')
m = re.search(r'^%s\b.*?(?=^\d+\.\d+\.\d+\b|\Z)' % re.escape(A.version), cl, re.M | re.S)
w('### What is new in %s' % A.version)
w('')
w('```\n' + (m.group(0).strip() if m else '(no change-log entry for %s yet)' % A.version) + '\n```')
w('')

# materials: from the built module when there is one, else art/
w('### Materials in the module')
w('')
entries = []
if os.path.exists(VMOD):
    with zipfile.ZipFile(VMOD) as z: entries = [(i.filename, i.file_size) for i in z.infolist() if not i.is_dir()]
    # art/ (core standards, "Art outside images/"): its pictures are counted as images, any sounds in it as sounds
    entries = [(('sounds/' if re.search(r'\.(wav|mp3|ogg)$', n, re.I) else 'images/') + n[4:] if n.startswith('art/') else n, s) for n, s in entries]
    src = 'the built module `%s`' % os.path.basename(VMOD)
else:
    for d in ('art', 'art_extra'):
        p = os.path.join(ROOT, d)
        if os.path.isdir(p):
            for f in os.listdir(p):
                fp = os.path.join(p, f)
                if os.path.isfile(fp):
                    folder = 'sounds' if re.search(r'\.(wav|mp3|ogg)$', f, re.I) else 'images'
                    entries.append(('%s/%s' % (folder, f), os.path.getsize(fp)))
    src = '`art/` (no built module found)'
w('Counted from %s. Families are the file-name prefix before the first `_`.' % src)
w('')
for folder, what in (('images', 'Images'), ('sounds', 'Sounds')):
    fam = collections.OrderedDict()
    for n, s in sorted(entries):
        if not n.startswith(folder + '/'): continue
        b = n.split('/', 1)[1]
        k = (re.split(r'[_\-. ]', b)[0] or b).lower()
        fam.setdefault(k, []).append((b, s))
    if not fam: continue
    tot = sum(s for v in fam.values() for _, s in v)
    w('**%s:** %d files, %.1f MB' % (what, sum(len(v) for v in fam.values()), tot / 1e6))
    w('')
    single = [x for k, v in fam.items() if len(v) == 1 for x in v]   # one-file families go together
    fam = collections.OrderedDict((k, v) for k, v in fam.items() if len(v) > 1)
    if single: fam['(single files)'] = single
    w('| Family | Files | MB | Examples |'); w('|---|---:|---:|---|')
    for k, v in sorted(fam.items(), key=lambda kv: (kv[0] == '(single files)', -len(kv[1]))):
        w('| %s | %d | %.2f | %s |' % (k if k.startswith('(') else '`%s`' % k, len(v), sum(s for _, s in v) / 1e6, ', '.join('`%s`' % b for b, _ in v[:3])))
    w('')
# data shipped as resources
res = collections.Counter()
for n, _ in entries:
    m2 = re.match(r'(%s|ccue)/(\w+)/[^/]+\.(txt|tsv|properties|html|plan|json)$' % re.escape(PKG), n)
    if m2: res['%s/%s (.%s)' % (m2.group(1), m2.group(2), m2.group(3))] += 1
if not res:   # no module: count the sources
    for d, ext in (('scenarios', 'txt'), ('i18n', 'properties'), ('lessons', 'txt'), ('rules', 'html'), ('plans', 'plan')):
        p = os.path.join(ROOT, 'engine', 'src', PKG, d)
        if os.path.isdir(p): res['%s/%s (.%s)' % (PKG, d, ext)] = len([f for f in os.listdir(p) if f.endswith('.' + ext)])
if res:
    w('**Data resources:** ' + '; '.join('`%s` %d' % (k, v) for k, v in sorted(res.items())))
    w('')
i18n = os.path.join(ROOT, 'engine', 'src', PKG, 'i18n')
if os.path.isdir(i18n):
    langs = []
    for f in sorted(os.listdir(i18n)):
        if re.search(r'_[a-z]{2}(_[A-Z]{2})?\.properties$', f) or f == PKG + '.properties':
            n = sum(1 for l in rd('engine', 'src', PKG, 'i18n', f).splitlines() if re.match(r'^\s*[\w.\-]+\s*[=:]', l))
            langs.append('%s %d' % (re.sub(r'^[^_]*_?|\.properties$', '', f) or 'en', n))
    w('**Translations (keys per language):** ' + ', '.join(langs))
    w('')
cat = os.path.join(ROOT, 'engine', 'src', PKG, 'scenarios', 'catalogue.tsv')
if os.path.exists(cat):
    rows = [r for r in rd('engine', 'src', PKG, 'scenarios', 'catalogue.tsv').splitlines() if r.strip() and not r.startswith('#')]
    head = rows[0].split('\t') if rows and all(re.match(r'^[a-z_ ]+$', c) for c in rows[0].split('\t')) else None
    w('**Scenario catalogue** (`scenarios/catalogue.tsv`): %d scenarios%s' % (len(rows) - (1 if head else 0), ('; columns: ' + ', '.join('`%s`' % c for c in head)) if head else ''))
    w('')
for cr in ('CREDITS.txt', 'SOUND_CREDITS.txt'):
    t = rd('module', cr).strip()
    if t:
        w('<details><summary>%s</summary>\n\n```\n%s\n```\n</details>\n' % (cr, t))

# ---------------------------------------------------------------- Part 2: reuse
w('## Part 2. Reusing it')
w('')
core_md = re.sub(r'<!--.*?-->\s*', '', rd('tools', 'release_guide_core.md'), flags=re.S).strip()
if core_md:
    w(re.sub(r'^#+ .*\n', '', core_md, count=1).strip()); w('')


def java_classes(base):
    """[(package, class, kind, first sentence, extends/implements names, imports)] for every top-level type under base."""
    out = []
    for dp, _, fs in os.walk(base):
        for f in sorted(fs):
            if not f.endswith('.java'): continue
            s = open(os.path.join(dp, f), encoding='utf-8', errors='replace').read()
            pm = re.search(r'^package ([\w.]+);', s, re.M)
            cm = re.search(r'((?:/\*\*(?:(?!\*/).)*\*/\s*)?)(?:@\w+(?:\([^)]*\))?\s*)*^(?:public |final |abstract |sealed |non-sealed )*(class|interface|enum|record|@interface) (\w+)([^{]*)\{', s, re.M | re.S)
            if not cm: continue
            doc = re.sub(r'^\s*/\*\*|\*/\s*$', '', cm.group(1).strip())
            doc = re.sub(r'^\s*\* ?', '', doc, flags=re.M)
            if not doc.strip():   # a // comment block right above the type instead
                before = s[:cm.start(2)].rstrip().splitlines()
                c = []
                for l in reversed(before):
                    if l.strip().startswith('//'): c.insert(0, l.strip()[2:])
                    elif l.strip().startswith('@'): continue
                    else: break
                doc = ' '.join(c)
            sup = re.findall(r'\b([A-Z]\w*)', re.sub(r'<[^>]*>', '', cm.group(4)))
            imps = set(re.findall(r'^import (?:static )?(ccue\.[\w.]+?)(?:\.\*)?;', s, re.M))
            out.append((pm.group(1) if pm else '', cm.group(3), cm.group(2), first_sentence(doc) if doc.strip() else '', sup, imps, len(s.splitlines())))
    return out


def classes_table(title, bases, note):
    cl = []
    for b in bases:
        if os.path.isdir(os.path.join(ROOT, b)): cl += [(b,) + c for c in java_classes(os.path.join(ROOT, b))]
    if not cl: return []
    w('### %s' % title); w(''); w(note); w('')
    by = collections.OrderedDict()
    for c in sorted(cl, key=lambda c: (c[1], c[2])): by.setdefault(c[1], []).append(c)
    for p, cs in by.items():
        w('**`%s`** (%d types, %d lines; `%s`)' % (p, len(cs), sum(c[7] for c in cs), cs[0][0]))
        w('')
        w('| Type | Lines | What it is |'); w('|---|---:|---|')
        for c in cs: w('| `%s`%s | %d | %s |' % (c[2], '' if c[3] == 'class' else ' (%s)' % c[3], c[7], cell(c[4]) or '_(no javadoc)_'))
        w('')
    return cl


w('## Part 3. The code, class by class')
w('')
w('Each table is generated from the source in the bundle: the first sentence of each top-level type\'s javadoc. "Lines" '
  'counts the whole file. Core types (`ccue.*`) are the same in every UE module at the pinned core release; the game\'s '
  'types are where its rules and look live.')
w('')
core_cl = classes_table('Shared core (`ccue`, %s)' % (CORE_TAG.split(' (')[0] if CORE_TAG else 'core'), ['core'],
                        'Copied unchanged from cc-ue-core into `core/` by `tools/sync-core.sh`; never edited in the game. '
                        'Reuse these as they are: a new module pins the same core release.')
game_cl = classes_table('The game (`%s`)' % PKG, ['engine/src', 'vassal/src', 'results'],
                        'The game\'s own code: rules engine (`engine/src`, plain Java 11, no Vassal), view and Vassal glue (`vassal/src`).')
# core seams the game uses
core_names = {c[1] + '.' + c[2]: c for c in core_cl}
use = collections.defaultdict(set); impl = collections.defaultdict(set)
for c in game_cl:
    for i in c[6]:
        if i in core_names: use[i].add(c[2])
        elif i.rsplit('.', 1)[0] in {k.rsplit('.', 1)[0] for k in core_names}:
            for k in core_names:
                if k.startswith(i + '.'): pass
    for s in c[5]:
        for k in core_names:
            if k.endswith('.' + s): impl[k].add(c[2])
if use or impl:
    w('### Where the game plugs into core')
    w('')
    w('Core types the game imports (by name) or extends/implements: these are the seams a new module fills in.')
    w('')
    w('| Core type | Extended or implemented by | Imported by (game types) |'); w('|---|---|---|')
    for k in sorted(set(use) | set(impl), key=lambda k: (-len(impl.get(k, ())), -len(use.get(k, ())), k)):
        u = sorted(use.get(k, ())); i = sorted(impl.get(k, ()))
        w('| `%s` | %s | %s |' % (k, ', '.join('`%s`' % x for x in i) or '', (', '.join('`%s`' % x for x in u[:8]) + (' +%d' % (len(u) - 8) if len(u) > 8 else ''))))
    w('')
tests = [c for b in ('engine/test', 'harness') if os.path.isdir(os.path.join(ROOT, b)) for c in java_classes(os.path.join(ROOT, b))]
if tests:
    w('### Tests and harnesses')
    w('')
    w('| Type | Package | What it checks |'); w('|---|---|---|')
    for c in sorted(tests, key=lambda c: (c[0], c[1])): w('| `%s` | `%s` | %s |' % (c[1], c[0] or '(default)', cell(c[3]) or '_(no javadoc)_'))
    w('')

# ---------------------------------------------------------------- tools and design notes
w('## Part 4. Build tools and design notes')
w('')


def head_line(path):
    try: s = open(path, encoding='utf-8', errors='replace').read(4000)
    except OSError: return ''
    m = re.search(r'"""(.*?)(?:"""|\n\s*\n)', s, re.S)
    if m and m.group(1).strip(): return first_sentence(m.group(1))
    c = []
    for l in s.splitlines():
        if l.startswith('#!'): continue
        if l.startswith('#') or l.startswith('//'): c.append(l.lstrip('#/ ').strip())
        elif c or l.strip(): break
    return first_sentence(' '.join(c)) if c else ''


tl = []
for dp, ds, fs in os.walk(os.path.join(ROOT, 'tools')):
    ds[:] = sorted(d for d in ds if not d.startswith('.') and d not in ('__pycache__', 'test-reports'))
    if dp.count(os.sep) - ROOT.count(os.sep) > 3: continue
    for f in sorted(fs):
        if re.search(r'\.(py|sh|java|js|mjs)$', f): tl.append((os.path.relpath(os.path.join(dp, f), ROOT), head_line(os.path.join(dp, f))))
if tl:
    w('### Tools (`tools/`)'); w('')
    w('| Tool | What it does |'); w('|---|---|')
    for p, h in tl: w('| `%s` | %s |' % (p, cell(h) or ''))
    w('')
dl = []
for dp, ds, fs in os.walk(os.path.join(ROOT, 'docs')):
    ds.sort()
    for f in sorted(fs):
        if f.endswith('.md'):
            s = rd(os.path.relpath(os.path.join(dp, f), ROOT))
            t = (re.search(r'^# (.+)$', s, re.M) or re.search(r'(.+)', s or ' '))
            body = [p for p in re.split(r'\n\s*\n', s) if p.strip() and not p.lstrip().startswith(('#', '|', '```', '<'))][:1]
            dl.append((os.path.relpath(os.path.join(dp, f), ROOT), t.group(1).strip() if t else f, first_sentence(body[0], 260) if body else ''))
if dl:
    w('### Design notes in the source (`docs/`)'); w('')
    w('| File | Title | Opening |'); w('|---|---|---|')
    for p, t, b in dl: w('| `%s` | %s | %s |' % (p, cell(t), cell(b)))
    w('')
cd = os.path.join(CORE_CLONE, 'docs')
if os.path.isdir(cd):
    w('### Core standards and designs (cc-ue-core `docs/`)'); w('')
    w('The headings of each core document, read from the cc-ue-core clone beside this repository at packaging. The full text is in cc-ue-core.')
    w('')
    for f in sorted(os.listdir(cd)):
        if not f.endswith('.md') or f in ('game-pulse.md', 'CHANGES.md'): continue
        s = open(os.path.join(cd, f), encoding='utf-8', errors='replace').read()
        t = re.search(r'^# (.+)$', s, re.M)
        hs = re.findall(r'^## (.+)$', s, re.M)
        w('- **`docs/%s`**, %s%s' % (f, t.group(1).strip() if t else f, (': ' + '; '.join(re.sub(r'\s*\(.*?\)', '', h).strip() for h in hs)) if hs else ''))
    w('')

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, 'w', encoding='utf-8') as h: h.write('\n'.join(L).rstrip() + '\n')
print('release guide: %s (%d lines, %d core types, %d game types)' % (os.path.relpath(OUT, ROOT), len(L), len(core_cl), len(game_cl)))
