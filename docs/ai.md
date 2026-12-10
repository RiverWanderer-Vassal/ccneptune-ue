# AI opponent (Neptune; inherited from CCA)

## Neptune: where the bot stands (bot thread, 12 Nov 2026)
Mark, 12 Nov 2026: "a rules compliant bot for CC Neptune". The bot thread owns this file, `HeuristicBot`, `AiRules`, `BotMatch`, `BotStats`, `HeuristicBotV1` and `BotRulesSoak` (cc-ue-core `docs/ownership.md`). The CCNep thread owns the rules engine. Direction for all the bots: cc-ue-core `docs/ai-opponent.md`, "Direction". **Tactics are game-side:** Neptune's are its own, not CCN's or CCA's.

- **Rules compliance:** the bot answers only from the choices the engine offers, and the engine refuses anything else, so the bot keeps whatever rules the engine enforces. `BotRulesSoak` proves it: every scenario, the bot against itself and against random play, counting every refused answer.
  - 0.0.2: 90 games on N01, N02, N05; 36,336 bot answers, **0 refused**, 0 stuck, 0 failed, 0 replay differences.
  - Re-run it with each naval milestone, so new rules are met by the bot's choices from the first build.
- **Strength (0.0.2):** the inherited CCA first level beats random in 40 of 40 games on the two ready scenarios. A median of 37 turns a side: too slow, as in CCA.
- **Judgement still CCA's:** it values ships as Ancients units (close and ranged combat, evade, support). The naval judgement comes with the rules, milestone by milestone, each item citing its rule ID in `claude/neptune-ue-rules-spec.md`:

  | Milestone | Bot judgement to add |
  |---|---|
  | 0.0.3 Ram, Diekplus, Reinforced Rams, Archers | Ram as a move-and-attack: expected Ram-face hits against class ignores (`NEP.R.RAM`, `NEP.Q10`), the extra MP, no battle back, the Masts/Sails self-hit (`NEP.U12`); a ram against a close combat; Diekplus (`NEP.Q24`); defender replies: Archers or evade (`NEP.U3`), Reinforced Rams (`NEP.U4`), evading a ram (`NEP.Q22`). |
  | 0.0.4 Cards, Swell, Squall | Card values for the Neptune deck (Ramming Speed `NEP.U5`, Boarding `NEP.U2`, Fire Attack `NEP.Q16`, Neptune's Wrath, Rally `NEP.U6`); Swell and Squall in movement and dice (`NEP.Q18`). |
  | 0.0.5 Crew & Weapons | Marines, Transports (attached: no ram or evade), Corvus, Fire. |
  | 0.0.6 Wind and Sails | Masts or Sails flips (`NEP.Q20`); downwind movement (`NEP.U19`); unordered ships under Sail; Gale ends the battle (`NEP.Q19`). |

- **Then:** pace (force results), and a look-ahead on core's `ccue.ai.Lookahead` once a fast game copy exists. CCA's look-ahead comes first, and Neptune follows its shape.


The design for all four UE games is in cc-ue-core `docs/ai-opponent.md`. The framework is core's `ccue.ai` (v0.3.0); this file covers what is CCA's own.

## First level: `ccnepue.engine.HeuristicBot`
- **What it is.** A heuristic player for the standard two-player game, implementing `ccue.ai.Bot<Game, Action>`. It answers every decision kind and explains each choice (`reason()`). It sees only its own hand.
- **What it does at each decision:**

  | Decision | How it chooses |
  |---|---|
  | **Cards** | By what the card could order: units in the named sections, troop types up to the Command count, a leader's group, the Tactic's effect (Clash of Shields for units in contact, Darken the Sky for missile units, Rally for lost blocks, Counter Attack as the mirrored last card). First Strike is kept for the reaction. |
  | **Orders** | The units with the most potential (the best strike reachable this turn, or a weak unit's escape). |
  | **Moves** | Each hex's best strike, less what the enemy could put on the unit there, plus support and ground gained. A unit moved beyond its battle allowance does not count its strike. |
  | **Battles** | Expected hits (capped at the blocks) plus the chance of a banner, less the battle back. Close Combat against a unit that may evade is worth less. |
  | **Defender** | First Strike when its battle back would hurt first; evasion when standing would cost clearly more than evading (light units evade). |
  | **Other choices** | All flags ignored that may be. Retreats and evasions to the safest step, near friends. Leaders go onto friendly units. Momentum Advances and bonus Close Combats only when they gain. Rally picks the unit with most blocks lost. |
- **Dice and hits.** Dice counts come from the engine itself (`Combat.Strike.dice`, with the unit placed on the hex being judged). Hit chances come from the die: the target's colour; swords in Close Combat for units that hit on them, less what the target ignores; helmets with a leader attached or beside.
- **Epic and the solo card systems** (`g.epic`, `g.solo`) get a random legal answer for now, with an empty reason.
- **Settings.** The weights are system properties: `-Dai.danger=0.6 -Dai.support=0.15 -Dai.closer=0.08 -Dai.banner=2.5 -Dai.back=0.9 -Dai.minAttack=-0.3 -Dai.urge=0.03 -Dai.urgeFrom=8`.

## Adapter: `ccnepue.engine.AiRules`
`ccue.ai.Rules<Game, Action>`: the decision in hand, apply, history, the random player, and the replay check.

## Measuring: `ccnepue.engine.BotMatch` (engine/test)
```
java -cp <classes> ccnepue.engine.BotMatch [games per scenario and side] [--scen all|001,002...] [--vs random|<Bot class>] [--opts A,B]
```
Core's `ccue.ai.Match` plays the games. The bot sits on each side in turn, in every ready standard-board scenario. Every game must end and replay identically. The run reports random fallbacks by decision and the bot's choices by kind.

`HeuristicBotV1` (engine/test) is the frozen yardstick: a change to the bot should beat it clearly over both sides. Two identical bots win 50%.

**First results (6 Nov 2026), one game per scenario and side against random:**
- 233 ready scenarios, 466 games: the bot won 465 and 1 had no winner.
- 0 stuck, 0 failed, 0 replay differences; 0 random fallbacks in 90,497 choices.
- Median 20 turns per side; 426 s.

**Tuning (6 Nov 2026),** 20 games against the yardstick on scenarios 001–010 (both sides):

| Setting | Bot won | Turns per side |
|---|---|---|
| Default | 45% (two identical bots: noise around 50%) | 24 |
| `-Dai.danger=0.35 -Dai.closer=0.15` (less fear, more pull forward) | 40% | 19 |
| `-Dai.minAttack=-0.8 -Dai.back=0.6` (bolder attacks) | 40% | 28 |

No setting beats the default, and the yardstick ignores these properties.

**Against the players** (tournament logs: 1,720 standard games from the article pages and the forum round threads, modules v3.2 to v4.3; v3 logs give only cards, dice and turns):

| Habit | Players | Bot (bot against bot, 001–040) |
|---|---|---|
| Turns per side (median) | 9 | 24 (20 with urgency) |
| Targets at 4 blocks | 49% | 30% |
| Targets at 1 or 2 blocks | 25% | 38% |
| Light units evading a sure Close Combat (attacker without missiles) | 21% | 48% |
| First Strike per 100 sure Close Combats | 5.4 | 9.1 |
| Mounted attacks on foot | 56% | 65% |

- **Evasion and First Strike like the players** (evade only when standing costs at least a block more; First Strike only for 1.3 hits or a 30% banner): the bot won 35% of 60 games against the yardstick. It is weaker, so this was not kept.
- **Urgency** (kept): after its 8th turn the bot's pull toward the enemy grows by `ai.urge` 0.03 a turn (`-Dai.urge`, `-Dai.urgeFrom`). It won 50% of 60 games against the yardstick, the median fell from 24 to 20 turns a side, and nothing got stuck. Without it, two cautious bots once faced each other for 3,000 turns in 002 Crimissos River. Stronger settings (0.06 from turn 6: 48%; 0.1 from turn 5: 40%) were no better.
- **Against random, with urgency:** 465 of 466 won in 233 scenarios; 0 stuck; 0 fallbacks; median 18 turns a side.

The rest of the players' pace is left to the look-ahead, as in CCN.

## Next
1. **Learn more from tournament games:** targets (players attack full units far more), and fit the evaluation to the players' choices.
2. **Look-ahead** on core's `ccue.ai.Lookahead`. It needs a fast `Game` copy with the hidden cards re-dealt; CCA's `restore` replays the history today.
3. **Epic and the solo card systems.**
