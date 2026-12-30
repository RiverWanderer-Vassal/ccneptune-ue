Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune Ultimate Edition 0.0.69: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.183.0 (1ded21c)). It travels with the release: `CommandsColorsNeptuneUltimateEdition.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Neptune Ultimate Edition for Vassal")
- **Version:** 0.0.69; **library description:** Ultimate Edition - galley battles for Commands & Colors: Ancients
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.183.0 (1ded21c))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.69

```
0.0.69 (30 Dec 2026) - Back and Reset, buttons that stay put, luck at the end of a game, right-click actions
- Buttons now keep their places for the whole run of a question, even when their words change between presses (Ignore 2 flags, then Ignore 1 flag). An answer that is no longer offered shows greyed in its place, and a place never gets narrower while the question lasts.
- The same holds for the buttons beside the ship: the bubble stays on the same side of the ship and keeps its size until the question moves on.
- Game over: a new line, "Luck better than this share of games", says how lucky each side's dice were (50% is average luck). Under the heading, a short line now says how the luck ran and how close the battle was.
- Scenario browser: the battle map now takes as much of the middle column as it can, with the tours and the battle's details below it.
- Cards at the same sizes as in the other modules: the hand down the left starts at a width that suits your screen and keeps the width you drag it to, and its cards grow with it, overlapping to their titles when the hand is long.
- Each move's time is kept in the game's saves and logs, so a replayed game knows when it was played.
- Back and Reset in the prompt strip while you order, move, battle or choose a card, as in the other modules: Back takes back your last step, Reset goes back to the start of the phase. They grey out, with the reason, once dice have rolled, a card has been drawn or your opponent has answered. They replace the "Un-order" buttons: a second click on a ship while ordering still takes its order back.
- Done ordering, Finish movement and Finish combat: red with "!" while ships can still be ordered, move or battle, green with a tick when none can. The labels now stay short; how many are ordered, and how many more can be ordered, move or battle, shows when you hover over the button. The prompt now names the button you actually see ("then Finish movement", "Finish combat to end the turn", "Done ordering"), never a plain "Done" that isn't there.
- Double-click a ship while moving: movement now ends whenever any of your ships can battle, not only the one you clicked (it then battles if it can). When ending the phase would roll dice or draw a card and can't be taken back, you are asked first (with "Double-click: Always").
- Right-click one of your ships while moving: it is selected, and its actions from the prompt strip (such as moving off the battlefield) are in the menu: right-click, choose, release.
- The hand in a window of its own: the window's title names whose hand it is ("Roman hand") and a band in the army's colour runs round it, so the cards have the whole window.
- Help › Privacy, full details: Your data now says you can complain through Help › Report an issue (choose "Request"), that a complaint is acknowledged within 30 days and looked into, and that you can also complain to the UK Information Commissioner's Office. In all 11 languages.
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

**Translations (keys per language):** da 2609, de 2609, en 2208, es 2609, fr 2609, it 2609, ja 2609, ko 2609, nl 2609, pl 2609, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2609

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
