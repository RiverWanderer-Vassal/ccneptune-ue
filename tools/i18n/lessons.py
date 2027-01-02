#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
"""Lesson translations (Mark, 22 Dec 2026: "given that we are headlining multi-language support, lessons in the selected
language are pretty important").

A lesson's translation is engine/src/<pkg>/lessons/<id>_<lang>.txt (the game's lessons folder, found by its index.txt).
Synced from cc-ue-core templates/repo by tools/align-repo.sh: edit it there, not here. It holds only what the player reads: one line
"<key>: <text>" for each title/rules/say/done/todo/hint/success line of the English lesson, the key being the first 8 hex
digits of the SHA-1 of the English text (core ccue.lesson.LessonText.lineKey). Steps, waits and the buttons a step lights always come from
the English file, so a translation never changes what a lesson asks for. An English line changed later has a new key:
it shows in English until it is translated again (`check` lists it as missing, and the old line as stale).

  python3 tools/i18n/lessons.py skeleton <lang> <id>...   write/refresh the translation file(s): each English line as a
                                                         comment, then its key and the translation kept from before
  python3 tools/i18n/lessons.py check [<lang>...]         translated / missing / stale lines, tags and {settings} kept
  python3 tools/i18n/lessons.py terms <lang> <id>...      the module's own words for the <b>button names</b> a lesson uses
"""
import hashlib, json, os, re, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
def _lessons_dir():
    src = os.path.join(ROOT, "engine", "src")
    for d in sorted(os.listdir(src)) if os.path.isdir(src) else []:
        p = os.path.join(src, d, "lessons")
        if os.path.isfile(os.path.join(p, "index.txt")):
            return p
    return os.path.join(src, "lessons")
LDIR = _lessons_dir()
I18N = os.path.join(ROOT, "tools", "i18n")
LANGS = ["da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh"]
READ = re.compile(r"^\s*(title|rules|say|done|todo|hint|success):\s*(.*?)\s*$")


def key(text):
    return hashlib.sha1(text.strip().encode("utf-8")).hexdigest()[:8]


def english_lines(lid):
    """The lesson's readable lines, in order: (directive, text, key); repeated texts once."""
    out, seen, scen = [], set(), False
    for raw in open(os.path.join(LDIR, lid + ".txt"), encoding="utf-8").read().splitlines():
        s = raw.strip()
        if scen:
            scen = s != "end"; continue
        if s == "scenario:":
            scen = True; continue
        m = READ.match(raw)
        if m and m.group(2) and key(m.group(2)) not in seen:
            seen.add(key(m.group(2))); out.append((m.group(1), m.group(2), key(m.group(2))))
    return out


def read_tr(path):
    tr = {}
    if os.path.isfile(path):
        for raw in open(path, encoding="utf-8").read().splitlines():
            s = raw.strip()
            if not s or s.startswith("#") or s.find(":") != 8: continue
            if s[9:].strip(): tr[s[:8].lower()] = s[9:].strip()
    return tr


def tr_path(lid, lang):
    return os.path.join(LDIR, f"{lid}_{lang}.txt")


def skeleton(lang, ids):
    for lid in ids:
        path = tr_path(lid, lang); old = read_tr(path)
        lines = [f"# Lesson {lid} in {lang}: tools/i18n/lessons.py (one line per English line, by its key; untranslated lines stay English)"]
        for d, en, k in english_lines(lid):
            lines += ["", f"# {d}: {en}", f"{k}: {old.get(k, '')}".rstrip() + ("" if old.get(k) else " ")]
        open(path, "w", encoding="utf-8").write("\n".join(l.rstrip() for l in lines) + "\n")
        print(path)


TAG = re.compile(r"<\s*(/?)\s*([a-zA-Z]+)[^>]*>")


def tags(t):
    return sorted(("/" if m.group(1) else "") + m.group(2).lower() for m in TAG.finditer(t))


def lesson_ids():
    return [l for l in open(os.path.join(LDIR, "index.txt"), encoding="utf-8").read().split() if l and not l.startswith("#")]


def check(langs):
    bad = 0
    for lang in langs:
        tot = miss = stale = 0; done = []
        for lid in lesson_ids():
            path = tr_path(lid, lang)
            if not os.path.isfile(path): continue
            en = {k: (d, t) for d, t, k in english_lines(lid)}; tr = read_tr(path)
            for k, t in tr.items():
                if k not in en:
                    stale += 1; print(f"{lang} {lid}: stale line {k} (its English has changed or gone)"); continue
                if tags(t) != tags(en[k][1]):
                    bad += 1; print(f"{lang} {lid} {k}: HTML tags differ: {tags(en[k][1])} vs {tags(t)}")
                for ph in re.findall(r"\{[a-z]+\}", en[k][1]):
                    if ph not in t: bad += 1; print(f"{lang} {lid} {k}: {ph} missing")
                if "Preferences" in t: bad += 1; print(f"{lang} {lid} {k}: the word 'Preferences' is replaced on Macs: write {{settings}} or the language's word")
            m = [k for k in en if k not in tr]; miss += len(m); tot += len(en)
            done.append(f"{lid}{'' if not m else f'({len(en) - len(m)}/{len(en)})'}")
        print(f"{lang}: {tot - miss}/{tot} lines translated, {stale} stale: {' '.join(done) or 'none'}")
    print("problems:", bad)
    return bad


def terms(lang, ids):
    en = json.load(open(os.path.join(I18N, "en.json"), encoding="utf-8"))
    xx = json.load(open(os.path.join(I18N, lang + ".json"), encoding="utf-8"))
    gmt = os.path.join(I18N, "gmt")
    for f in (f"en.gmt.json", f"{lang}.gmt.json"):
        if os.path.isfile(os.path.join(gmt, f)):
            (en if f.startswith("en.") else xx).update(json.load(open(os.path.join(gmt, f), encoding="utf-8")))
    norm = lambda s: re.sub(r"<[^>]+>|\u2026|\.\.\.|&|[:\u25be\u25bc]\s*$", "", s).strip().lower()
    by = {}
    for k, v in en.items():
        if isinstance(v, str) and len(v) < 60: by.setdefault(norm(v), []).append(k)
    for lid in ids:
        txt = open(os.path.join(LDIR, lid + ".txt"), encoding="utf-8").read()
        keys = re.findall(r"key:([\w.]+)", txt)
        names = re.findall(r"<b>(.*?)</b>", txt)
        print(f"## {lid}")
        for k in dict.fromkeys(keys):
            print(f"  lit: {k} = {en.get(k)!r} -> {xx.get(k)!r}")
        for n in dict.fromkeys(names):
            ks = by.get(norm(n), [])
            print(f"  <b>{n}</b> -> " + ("; ".join(f"{xx.get(k)!r} ({k})" for k in ks[:4]) if ks else "(no module string: translate as the glossary says)"))


if __name__ == "__main__":
    a = sys.argv[1:]
    if not a: sys.exit(__doc__)
    if a[0] == "skeleton": skeleton(a[1], a[2:])
    elif a[0] == "check": sys.exit(1 if check(a[1:] or LANGS) else 0)
    elif a[0] == "terms": terms(a[1], a[2:])
    else: sys.exit(__doc__)
