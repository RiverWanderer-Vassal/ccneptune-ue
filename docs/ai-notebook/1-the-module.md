Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune - Ultimate Edition for Vassal 0.0.98: module description and reuse guide

Generated from the source at packaging (31 Dec 2026, cc-ue-core v0.212.0 (6e1c937)). It travels with the release: `CommandsColorsNeptuneUltimateEditionforVassal.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Neptune - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.98; **library description:** Taking Neptune fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.212.0 (6e1c937))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.98

```
0.0.98 (31 Dec 2026) - Discord sign-in for two-player games; hidden hands fixes
- Fixed: a player who took a side with Vassal's own Choose side on joining could find their cards never opened in a hidden-hands game. The module now takes up the seat as soon as it is chosen.
- Sign in with Discord to play other people (Mark, 31 Dec 2026: "make it mandatory"): a two-player game starts, and is joined, only by players signed in with Discord. The module offers the sign-in when it is needed. Solo games and games against the computer need none, and games already under way go on as they were. In every language.
- Hidden hands, warnings (Mark, 31 Dec 2026: "a popup as well as to the log"): both players see a window, and the log a line, when a card was asked for before it was due or the cards are not dealt from this battle's deck; you see one, and the log a line, when the other computer looks at a card of yours that no rule shows, or takes your seat. New card draws are held to a tighter limit.
```

### Materials in the module

Counted from the built module `CCNeptuneUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 66 files, 8.3 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `cc` | 40 | 4.41 | `CC-Fire_Attack.gif`, `CC-Forward.gif`, `CC_Advance_Center.gif` |
| `dice` | 5 | 0.01 | `dice-banner.png`, `dice-heavy.png`, `dice-light.png` |
| `east` | 4 | 0.03 | `East_Admiral.png`, `East_Heavy2.png`, `East_Light.png` |
| `west` | 4 | 0.03 | `West_Heavy3.png`, `West_Light3.png`, `West_Medium2.png` |
| `terrain` | 2 | 0.10 | `terrain-brokenground.png`, `terrain-hill.png` |
| `ue` | 2 | 0.58 | `ue_tile.png`, `ue_tile.png` |
| (single files) | 9 | 3.15 | `Command_card_back.png`, `Crew chart.png`, `Marine.png` |

**Sounds:** 14 files, 2.7 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `film` | 10 | 2.68 | `film_end.mp3`, `film_intro_carthage_pipes.mp3`, `film_intro_carthage_war.mp3` |
| (single files) | 4 | 0.04 | `flip.mp3`, `move_foot.mp3`, `roll_dice.mp3` |

**Data resources:** `ccnepue/i18n (.properties)` 21; `ccnepue/scenarios (.tsv)` 1; `ccnepue/scenarios (.txt)` 3

**Translations (keys per language):** da 2665, de 2665, en 2259, es 2665, fr 2665, it 2665, ja 2665, ko 2665, nl 2665, pl 2665, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2665

**Scenario catalogue** (`scenarios/catalogue.tsv`): 3 scenarios; columns: `code`, `name`, `date`, `ready`

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE) - credits (licence terms: LICENSE.txt)

Game
- Neptune: a community galley-battle variant of Commands & Colors: Ancients, designed by Mark McGilchrist
  (commandsandcolors.net, Ancients forum). Rules, Crew & Weapons and the Naval Unit Chart (Nov 2026).
- Commands & Colors: Ancients is designed by Richard Borg and published by GMT Games (c) GMT Games.

VASSAL modules
- CCNep UE: module by Mark Benson (rules engine and interface, after his Commands & Colors: Ancients and
  Napoleonics Ultimate Editions).
- The Neptune v5 VASSAL module, whose board, ship labels, card pictures, dice and charts this module uses unchanged.
  The card pictures' sources are still to be confirmed (rules spec NEP.Q30).

Scenarios
- Arginusae, Ecnomus, Actium: Mark McGilchrist (commandsandcolors.net, 2020). Drepana and Salamis: from the v5 module.
```
</details>
