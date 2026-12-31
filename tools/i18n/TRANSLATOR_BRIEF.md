# Translating Neptune UE

Source: `tools/i18n/en.json` (key → English). English is definitive: a translation says what the English says, no more.
Output for language XX: `tools/i18n/XX.json`, then `write_props.py` writes `ccnepue_XX.properties`.

## One voice, one word (core standard, 31 Dec 2026)
- **One form of address per language, everywhere** (module, lessons, tours): de du · fr vous · es tú · it tu · nl je ·
  pl ty · da du · ja です/ます · ko 합니다/십시오 · zh 你. Never Sie, usted, Lei, u, -세요 or 您.
- **One word per game term.** Use `glossary_XX.md`; never a word its "Never" list names. Shared terms follow
  Commands & Colors: Napoleonics (ccnapoleonics-ue `tools/i18n/glossary_XX.md`). A new term gets its row in the
  glossary in the same change.
- A button or menu item named in a sentence or lesson uses that label exactly as the module shows it.
- No technical words in player text (server, service, secure dice): say what the player sees ("Online dice").

## Template rules (`python3 tools/i18n/check.py XX` enforces them)
- Keep every `{0}`, `{1}`…; reorder freely. Plurals `{n|one:…|other:…}` use the language's CLDR categories
  (pl one/few/many/other; ja ko zh other only).
- Keep HTML tags and their count, and `\n` line breaks where the English has them.
- Proper names (people, places, armies) as the scenario files give them.

## New texts
`python3 tools/i18n/sync.py`, fill `todo.json`'s keys in each `XX.json` with the glossary open, then `check.py XX`,
`check_coverage.py`, `write_props.py`, and delete `todo.json`.
