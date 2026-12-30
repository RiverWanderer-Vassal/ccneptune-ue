Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune Ultimate Edition 0.0.64: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.167.0 (e04fe06)). It travels with the release: `CommandsColorsNeptuneUltimateEdition.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Neptune Ultimate Edition for Vassal")
- **Version:** 0.0.64; **library description:** Ultimate Edition - galley battles for Commands & Colors: Ancients
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.167.0 (e04fe06))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.64

```
0.0.64 (30 Dec 2026) - Help and Tools from the shared core; one window at a time on first run
- Help and Tools are now built by the shared core, the same way in every module. Help's order is now Rules, Ask AI, Player Aids, Battle notes, Community, Report an issue, Privacy.
- First run: Quick setup comes first; once it closes, Start here opens. No windows are stacked on top of each other.
- Start here now goes straight into the battle: a side at random against the computer, with no stop at the scenario chooser.
- First battles are picked by the same rule as the other modules: small battles you can play against the computer, never a tournament round.
- Quick setup no longer promises lessons that Neptune doesn't have; it points to Start here instead.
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

**Translations (keys per language):** da 2500, de 2500, en 2176, es 2500, fr 2500, it 2500, ja 2500, ko 2500, nl 2500, pl 2500, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2500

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
