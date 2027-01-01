Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune - Ultimate Edition for Vassal 0.0.101: module description and reuse guide

Generated from the source at packaging (1 Jan 2027, cc-ue-core v0.226.0 (313b336)). It travels with the release: `CommandsColorsNeptuneUltimateEditionforVassal.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Neptune - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.101; **library description:** Taking Neptune fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.226.0 (313b336))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.101

```
0.0.101 (1 Jan 2027) - Unit summary and Shift, shared hand strip, Turn rules off…, battlefield buttons, Online
- Battlefield buttons, as the other games have them: a speech bubble to comment on the last action in your test report, a camera that saves a photo of the battlefield into the game's folder (faded once this moment's photo is taken), and, once the game is over, a button for the game's report or video.
- Display…: its own button beside Turn rules off… in the commands panel.
- More… now also has Player Aids, Battlefield in its own window (F6), Join an open game…, Get the game from… (take another player's copy when yours no longer matches the table) and Report an issue….
- Help › Submit: send a scenario, a variation or a feature request from the module.
- Scenario browser: Join an open game… and Open a file… beside Start, and Feedback… beside Battle notes.
- Unit details (Mark, 1 Jan 2027, all modules): one setting, "Unit summary on hover" (on at first), shows a ship's name and strength when the pointer rests on it. Hold Shift at any time for the full details, whatever the setting. Until you have used Shift three times, the summary ends with a faint "Hold Shift for details".
- The hand's strip and its own window now come from the code every game shares (Mark, 1 Jan 2027). Every card and the window button stay on the strip in every layout and window size. The window keeps its place and size, fits its cards as it opens, minimises, and goes back to the top or the left when you drag it there with Shift held (or close it). A fault where the hand's column could vanish after the module window was resized is fixed.
- Turn rules off…: a button in the commands panel (bottom right) in place of More… › Manual › Play in Manual. Online it shows "Waiting for …" until the other player answers, and a click takes the request back. With the rules off it reads "Turn rules on…" and pulses gently. Manual's tools stay in More… while the rules are off.
- The battle log's own window is the shared one; it keeps its place as before.
- Tools › Start here as a new player: the Start Screen as a new player sees it, with Start here open. Nothing is saved.
- Online: one button on the toolbar to connect, join a game, leave the game's room, or see the rooms and players, in place of Vassal's own server panel. Vassal's Retire button stays hidden.
- Hidden hands protect every card (Mark, 31 Dec 2026, all modules): Neptune's only hidden deck is the Command cards, and every one is already dealt locked. A new test plays games for each player and an observer, live and by email, and finds no card you haven't been shown in a save, a log, anything sent to the other computer or on the screen.
- Labels view (Mark, 31 Dec 2026, all modules): ships and admirals are drawn larger (a ship's label 36 mm wide on the 54 mm hex), in proportion to the other games' labels, with the admiral tucked in behind his ship and everything inside its hex. The ship's type (LS, MS, HS...) is written like the strength number, the same size on every label. Labels and One block are always flat: the tilted battlefield is for Blocks and Figures.
- Settings: "Start at the scenario browser next time" is now on the Game System tab, and the tabs come in the same order as in every other module (Game Display, Game Setup, Game System). Neptune has no Manual settings, so it has no Game Manual tab.
- The message shown when the module file is replaced while open now says "save, quit the module and open it again", in every language.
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

**Translations (keys per language):** da 2718, de 2718, en 2314, es 2718, fr 2718, it 2718, ja 2718, ko 2718, nl 2718, pl 2718, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2718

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
