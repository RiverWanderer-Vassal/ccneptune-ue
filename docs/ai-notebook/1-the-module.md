Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune - Ultimate Edition for Vassal 0.0.105: module description and reuse guide

Generated from the source at packaging (2 Jan 2027, cc-ue-core v0.262.0 (a779102)). It travels with the release: `CommandsColorsNeptuneUltimateEditionforVassal.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Neptune - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.105; **library description:** Taking Neptune fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.262.0 (a779102))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.105

```
0.0.105 (2 Jan 2027) - Take an order back with a click, the scenario browser as in every game, Recently played
- Ordering: a click on a ship that already has its order, while orders are left, takes that order back: its outline dims at once, and after a moment (so that a double-click still works) the note says "Order taken back from …". Where the rules keep the order, nothing changes and the note says why. Pointing at an ordered ship says "Take back this order" first. With every order given, a click still goes on to moving. Right-click also offers "Take back the order of…". (Mark, 2 Jan 2027, all five games.)
- A click means the ship or admiral drawn on top where you click, in every view, flat and tilted; an admiral can be clicked wherever he shows. A click on a ship that no order on the card can reach now says so, instead of doing nothing.
- Tilted battlefield, Blocks view: far up the board an admiral could hide almost wholly behind his ships. He now stands further left, so that much of him shows.
- Pointing and clicking on the battlefield now always means what is drawn under the pointer, in every view and at every tilt: a tall ship standing over the hex behind it means its own hex, and the open sea means the hex under it. Before, up to one click in five on a ship in the tilted view went to the wrong hex.
- Tilted battlefield: pictures lying flat on the board have smooth edges.
- Before a battle starts, the army bars show how many Command cards each side will begin with.
- The army bars show each side's objectives as small hex icons beside its Victory Banners, with a hover for each (in Actium, the Antonians' exit by the Octavian edge).
- With the battle log in a window of its own, the commands panel (Back, Reset, More… and the rest) stays at the bottom right, below where the log was, instead of moving up beside the hand.
- The scenario browser is laid out as in the other games: the battles down the left, the battlefield in the middle, and on the right "How do you want to play?", Players and Options, with Start the battle at the foot. Join an open game…, Open a file… and New scenario… stand beside Start. Rows wrap to fit, so nothing is cut at any window size.
- The scenario browser also looks as in the other games: sides and where to play are picked with buttons that fill when chosen, Start the battle is a dark button, and each battle in the list shows its code, name and year.
- Every window of the module ends with the battle's short name and code, such as "Chat · CCNep N01 3fa9c2", and the main window shows the battle's name while one is open, with "not logging" after it when Vassal isn't logging the game.
- The question at the top never lies under its answer buttons: when they leave too little room, the buttons move onto a row of their own below the question.
- Against the computer or in solo, you are never asked about a reaction when your hand holds no card that can answer. "Only ask when I hold a reaction card" (and its tick on the prompt) is now only for games against another player.
- Scenario browser: the battle's details under the map wrap to the column, so a small window no longer needs a sideways scroll bar.
- Scenario browser: Group by › Recently played lists the last 20 different battles you started, newest first, each saying when ("today", "yesterday", "3 days ago"). The other filters still narrow it. The first time, it is filled from the games already in your game folder.
- More… › Hand now offers "In its own window" first, ticked while the hand has its window. If you docked the hand before the window became the default, it opens in its window once; a dock you choose now is kept.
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

**Translations (keys per language):** da 2742, de 2742, en 2338, es 2742, fr 2742, it 2742, ja 2742, ko 2742, nl 2742, pl 2742, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2742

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
