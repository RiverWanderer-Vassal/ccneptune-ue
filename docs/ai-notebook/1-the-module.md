Commands & Colors: Neptune - Ultimate Edition for Vassal (CCNep UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Neptune - Ultimate Edition for Vassal 0.0.96: module description and reuse guide

Generated from the source at packaging (31 Dec 2026, cc-ue-core v0.211.2 (c504f0c)). It travels with the release: `CommandsColorsNeptuneUltimateEditionforVassal.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Neptune - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Neptune - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.96; **library description:** Taking Neptune fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnepue` (game) on `ccue` (shared core, cc-ue-core v0.211.2 (c504f0c))

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)

### What is new in 0.0.96

```
0.0.96 (31 Dec 2026) - Battle back or decline; unit details with the Shift key
- In new games every Battle Back is asked: Battle Back, or a red Decline (Neptune's rules say the defender "may" battle back; Mark, 31 Dec 2026: "Ability to decline battle back is an important tactical decision"). Varrobot always battles back. Games started before keep battling back by themselves.
- In new games, once no ordered ship can battle the combat phase ends by itself: there is no Finish combat to press, and End turn comes next and still waits for you. Solo and Epic games keep Finish combat, because there it also draws and ends the turn.
- New setting "Unit details", in place of Hover over pieces: With Shift key (the new choice: resting the pointer on a ship shows its side, type and strength; hold Shift for the full details, shown beside the ship, clear of it and its neighbours), On hover (the full details at once) or Off. A "None" choice stays Off.
- New setting "Played card: how to put it away": On hover (the note under a played card shows when you point at the card, and for your first few cards), Always or Off.
- Pieces now offers One block, its strength as a number, and One block, its strength as small blocks up its side, as two choices (the strength icons tick is gone). Labels and One block always show the strength; the strength tick is only for Blocks.
- Unavailable buttons are now veiled in the button's own grey, so they read as unavailable at a glance; their hover still says why.
- Hidden hands are offered again for new games between two players. They were held back while a new test played whole games between two copies of the module, live, by email and across this update: neither copy ever saw the other's cards, and every card was shown at the end.
- Playing by email with hidden hands: at the end of the game every card is shown on both computers (the end record could be refused by the closed game).
- By email, while the moves made since your last visit are being shown, your own moves (Concede included) wait until they have all been shown; a Concede pressed then could be lost.
- Trial moves on the battlefield (and Override) now use only what this computer may know of the hands.
- The Arginusae scenario's note on its islands no longer names hexes.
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

**Translations (keys per language):** da 2644, de 2644, en 2238, es 2644, fr 2644, it 2644, ja 2644, ko 2644, nl 2644, pl 2644, scen_da 17, scen_de 17, scen_es 17, scen_fr 17, scen_it 17, scen_ja 17, scen_ko 17, scen_nl 17, scen_pl 17, scen_zh 17, zh 2644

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
