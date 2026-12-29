// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.DiceEffect;
import ccue.engine.Msg;
import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import java.util.List;

/**
 * Which dice of a roll took effect, for the rings round them (core standard "Ring only the dice that took effect", core
 * v0.125.0 DiceEffect): no ring on a hit beyond the target's last block, none on flags at a ship the hits sank, none on
 * flags it ignored. Display only: read from the roll and the battle log after it (Neptune's own keys), never the rules.
 */
final class NepDiceEffect {
  private NepDiceEffect() {}
  /** How far back a roll's own log line is looked for. */
  static final int LOOKBACK = 300;

  /** {hit dice, flag dice} of roll i that took effect. */
  static int[] of(Game g, int i) {
    Game.Roll r = g.rolls.get(i);
    if (r.hitFaces == null) return new int[] { 0, 0 };
    int hitDice = 0, flagDice = 0;
    for (Face f : r.faces) { if (r.hitFaces.contains(f)) hitDice++; else if (f == Face.FLAG) flagDice++; }
    int hits = r.hits < 0 ? hitDice : Math.min(hitDice, r.hits), flags = r.flags < 0 ? flagDice : Math.min(flagDice, r.flags);
    Piece t = null; try { t = r.targetId >= 0 ? g.piece(r.targetId) : null; } catch (RuntimeException e) { t = null; }
    if (t == null) return new int[] { hits, flags };
    List<Msg> log = g.logMsgs();
    int[] w = DiceEffect.window(log, g.rolls.size(), i, j -> m -> m != null && DiceEffect.rollLine(m, g.rolls.get(j).faces, -1), LOOKBACK);
    int lost = -1, ignored = 0; boolean wiped = false;
    if (w != null) for (int k = w[0] + 1; k < w[1]; k++) {
      Msg m = log.get(k);
      if (m == null || m.args.length < 1 || DiceEffect.pid(m.args[0]) != t.id) continue;
      if ("log.loses".equals(m.key) && lost < 0 && hits > 0 && m.args.length > 1 && m.args[1] instanceof Integer) lost = (Integer) m.args[1];
      else if ("log.eliminated".equals(m.key) && hits > 0) { wiped = true; if (lost < 0) lost = blocksBefore(log, w[0], t); }   // sunk: no "loses" line, so its blocks before the roll
      else if ("log.ignoresFlags".equals(m.key) && m.args.length > 1 && m.args[1] instanceof Integer) ignored += (Integer) m.args[1];
    }
    return DiceEffect.settle(hits, flags, lost, wiped, ignored, w != null, t.gone, t.blocks);
  }
  /** The target's blocks before the log line at: what its last "loses" line before it left, else its starting blocks. */
  static int blocksBefore(List<Msg> log, int at, Piece t) {
    for (int k = at - 1; k >= 0; k--) {
      Msg m = log.get(k);
      if (m != null && "log.loses".equals(m.key) && m.args.length > 2 && DiceEffect.pid(m.args[0]) == t.id && m.args[2] instanceof Integer) return (Integer) m.args[2];
    }
    return t.startBlocks;
  }
}
