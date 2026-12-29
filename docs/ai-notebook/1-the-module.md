Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune Ultimate Edition 0.0.50: module description and reuse guide

Generated from the source at packaging (29 Dec 2026, cc-ue-core v0.150.0 (0bb5448)). It travels with the release: `CommandsColorsNeptuneUltimateEdition.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Neptune Ultimate Edition for Vassal")
- **Version:** 0.0.50; **library description:** Ultimate Edition - galley battles for Commands & Colors: Ancients
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.150.0 (0bb5448))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.50

```
0.0.50 (29 Dec 2026) - Manual play, Ask AI
- New: More… › Manual › Play in Manual…. The rules are switched off and both sides play by hand, as at a real table: drag a ship (with Shift, its Leader) to any hex, right-click a ship to take or recover a hit, order it, move it, attack with it or eliminate it, and use More… › Manual tools to roll dice, draw, discard or take back cards and change Victory Banners. Every change is written in the battle log, and a red RULES OFF strip shows across the battlefield. Online, your opponent is asked to agree first. Tick Supervised and the log also says, for each move and roll, whether the rules allow it.
- More… › Manual tools › Off the battlefield… lists the ships and Leaders that have left the battlefield: drag one onto a hex to bring it back.
- Back to the rules (or a click on the RULES OFF strip) first lists anything to put right, such as two ships on one hex or a hand of the wrong size, then turns the rules on again. With a battle left half-fought, play goes on from the start of that side's turn. The computer opponent waits while the table plays in Manual.
- A Manual change can't be taken back with Back: put it right with another change.
- New: Help › Ask AI opens the AI notebook for Neptune's rules, or for using this module, in your browser, with a line about your game copied to paste in front of your question.
```

### Materials in the module

Counted from the built module `CCNeptuneUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 79 files, 9.7 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `cc` | 40 | 4.41 | `CC-Fire_Attack.gif`, `CC-Forward.gif`, `CC_Advance_Center.gif` |
| `film` | 10 | 2.68 | `film_end.mp3`, `film_intro_carthage_pipes.mp3`, `film_intro_carthage_war.mp3` |
| `dice` | 5 | 0.01 | `dice-banner.png`, `dice-heavy.png`, `dice-light.png` |
| `east` | 4 | 0.03 | `East_Admiral.png`, `East_Heavy2.png`, `East_Light.png` |
| `west` | 4 | 0.03 | `West_Heavy3.png`, `West_Light3.png`, `West_Medium2.png` |
| `terrain` | 2 | 0.10 | `terrain-brokenground.png`, `terrain-hill.png` |
| (single files) | 14 | 2.44 | `Command_card_back.png`, `Crew chart.png`, `Marine.png` |

**Data resources:** `ccnepue/i18n (.properties)` 21; `ccnepue/scenarios (.tsv)` 1; `ccnepue/scenarios (.txt)` 3

**Translations (keys per language):** da 2248, de 2248, en 1896, es 2248, fr 2248, it 2248, ja 2248, ko 2248, nl 2248, pl 2248, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2248

**Scenario catalogue** (`scenarios/catalogue.tsv`): 3 scenarios; columns: `code`, `name`, `date`, `ready`

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Neptune Ultimate Edition (CCNep UE) - credits (licence terms: LICENSE.txt)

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
