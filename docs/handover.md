# CCNep UE handover

## Status (0.0.5, 13 Nov 2026)
- 0.0.5 rams, Diekplus, Reinforced Rams, Ramming Speed roll, Shearing (see CHANGELOG). Code: `Moves` (ramOptions,
  diekOptions, diekExit, ram, diekplus, halt, rammingSpeedCheck; `Piece.cont/spent/rsRolled/diek`), `Combat` (Ram proc,
  ramRoll, diekplusRoll, mastsHit). Actions RAM|ship|from|target, DIEKPLUS|ship|approach|enemy, DECLINE (stop after a
  Diekplus). Tests: ScriptedRules 135 checks.
- 0.0.2 sounds (MP3 via VASSAL's jlayer), Ecnomus towing; 0.0.3 play against the computer (core v0.7.0, bot thread); 0.0.4 Neptune combat (see CHANGELOG). Scenarios N01, N02, N05 all rules-complete.

## Status at 0.0.1 (12 Nov 2026)
- Fork of CCA UE 0.1.18 (core v0.6.5) with Neptune units, dice, deck, sea terrain, ordering and movement.
- Tests: ScriptedRules 56 checks; Soak 1,000 random games on all five scenarios, every replay identical.
- Rules authority: project doc `claude/neptune-ue-rules-spec.md`; Mark's rulings (12 Nov 2026) in its section 17. Fable's
  review of them: `claude/neptune-ue-answers-review.md`.

## Design decisions
- **Kept CCA's engine shape.** CCA constants renamed to Neptune cards where the mechanic matches (Probe/Advance/Assault
  = Order 2/3/4; Trident, Forward, Periplous = Coordinated Attack/Advance, Out Flanked; Metopon = Line Command;
  Boarding = Clash of Shields; Neptune's Wrath = I Am Spartacus; Archers = First Strike; Ramming Speed = Double Time;
  Fire Attack = Darken the Sky). Cards not in the Neptune deck keep their constants with count 0 (dormant code paths).
- **Terrain:** CCA tiles reused as the v5 module does: HILL = island (now impassable), SEACOAST = coast,
  BROKEN = shoal (stops a ship). CLEAR = open sea.
- **Attached transports** are a flag on their ship (`Piece.transport`), not a second unit in the hex: set up only by
  the scenario, moved and lost with the ship (NEP.Q8).
- **Leaders** never move alone (NEP.Q9): `Moves.canMove` refuses leaders; they move with their ship.
- **Weather cards** are handled in `Game.drawCard`: drawn = played and set aside (`Game.weather`, `swells`, `squalls`).
- **Board art:** the v5 sea board (1800 x 1450): hex centres x = 97 + 133.5 (c-1) on odd rows, 164 + 133.5 (c-1) on
  even rows, y = 145.5 + 115.5 (r-1).

## Hidden hands (0.0.14)
The dice service deals the Command cards (`HiddenHands`, `HiddenPlay`). From 0.0.14 (fairplay-service 0.6.65, core
v0.118.0) every request carries a seat's token and every deal is tied to its place in the game: start option
`HANDS_PROOF`. Games without that option were started by 0.0.13 and go on the old way; the service refuses new ones
from 0.0.13. Checks: `HiddenHandsTest`, and `harness/HiddenServiceCheck` against a local service.

## Next milestones (spec section 16)
1. Done in 0.0.4: Neptune combat (leader checks 2 dice/2 swords; leaders lost with their ship; SHS sword and flag
   ignores; ranged per Q25; transports; Corvus no-retreat; shoal rolls; Actium exit). Code: `Combat` (Strike, Battle,
   shoalCheck, adjacentEnemyCorvus), `Game.eliminate` (leader and transport banners), `Piece.rangedDice/range`.
   Inherited CCA code still present but dormant: lone-leader evade/escape, elephants, marsh, camps.
2. Done in 0.0.5: Ram, Diekplus, Reinforced Rams, Ramming Speed roll, Shearing. Archers was already per NEP.U3.
3. Next: card details: Scout draw 2 keep 1, Rally limits (U6), Counter Attack (U8), Neptune's Wrath ■ (U7).
4. Then Corvus freeing and Fire; then wind and sails (Sail ships may not ram or Diekplus when unordered, Q20; a
   Diekplus exit under Sail must be downwind, U19).

## Open with Mark
- Readings taken in 0.0.5, to confirm: a ship that enters a shoal on its way stops there, so it cannot then ram or
  Diekplus; an unattached Transport never evades a ram (the chart: never evades); the Super Heavy re-roll applies to
  every ram on it, a Super Heavy's included (only the 1-hit ignore is for non-SHS rammers); Ramming Speed's extra MP
  is used once the move has spent more than the allowance without the card; under Reinforced Rams both Masts
  self-hits are also taken together.
- Drepana and Salamis: left out (Mark, 12 Nov 2026) until their War Council is found; the converter lists them, commented out.
- Ecnomus: towing -1 MP confirmed (option TOWING_SLOW); detaching stays set-up only (NEP.Q8).
- Crew, equipment, sails and wind per scenario (NEP.Q28).
- Card picture sources (NEP.Q30).
- Sounds: done in 0.0.2 (MP3 through VASSAL's jlayer).

## Film music (0.0.35)
Films play CCA UE's own music (made from nothing by CCA's tools/make_film_music.py and make_martial_music.py): art/film_intro_<piece>.mp3 (sparta, rome, carthage_pipes, carthage_war, successors, persia_horns, persia_reed, hoplite, legion) and art/film_end.mp3, MP3 128k mono made with ffmpeg from CCA's sounds/*.wav. Like the rest of art/, they are not in git: take them from a delivered vmod's images/, or from iCloud CCUE/CCNep/src/film-music (the WAVs). Pieces are picked by the words of the side names (GameFilm.MUSIC_CULTURES).
