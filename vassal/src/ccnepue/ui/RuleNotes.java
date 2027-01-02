// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Board.Hex;
import ccnepue.engine.Decision;
import ccnepue.engine.Game;
import ccnepue.engine.Piece;
import ccue.engine.RulesNote;

/**
 * Neptune's reasons for core's rules notes (as CCA UE's RuleNotes): why the rules refuse a picked ship the hex the player
 * points at or clicks ("Rules note: <the rule>"). Moves: Game.whyNot (NEP.R.MOVE); battles: Game.whyNoAttack
 * (NEP.R.BATTLE); retreats: the retreat rule (NEP.R.RETREAT.2). Null where the rules allow it or give no reason (the
 * plain refusal stays). Display only: no rule reads it.
 */
final class RuleNotes implements RulesNote.Source<Game, Piece, Hex> {
  static final RuleNotes SOURCE = new RuleNotes();
  private RuleNotes() {}

  @Override public String why(Game g, Piece p, RulesNote.Kind kind, Hex h) {
    if (g == null || p == null || h == null || h.equals(p.hex)) return null;
    Decision d = g.decision(); if (d == null) return null;
    switch (kind) {
      case MOVE:
        if (d.kind != Decision.Kind.MOVE || g.destinations(p).containsKey(h)) return null;
        return rule(g.whyNot(p, h));
      case ATTACK:
        if (d.kind != Decision.Kind.COMBAT || g.targets(p).contains(h)) return null;
        return rule(g.whyNoAttack(p, h));
      case RETREAT:
        if ((d.kind != Decision.Kind.RETREAT && d.kind != Decision.Kind.EVADE) || d.subject != p.id || d.hexes.contains(h)) return null;
        return rule("why.retreatPath");
      default: return null;
    }
  }

  /** The kind of step a point on the board means for the picked piece now. */
  static RulesNote.Kind kindNow(Game g) {
    Decision d = g == null ? null : g.decision(); if (d == null) return RulesNote.Kind.OTHER;
    switch (d.kind) {
      case MOVE: return RulesNote.Kind.MOVE;
      case COMBAT: return RulesNote.Kind.ATTACK;
      case RETREAT: case EVADE: return RulesNote.Kind.RETREAT;
      default: return RulesNote.Kind.OTHER;
    }
  }

  /** The rule's words for a "why.<key>[:n…]" text, or null. */
  static String rule(String why) {
    if (why == null || !why.startsWith("why.")) return null;
    String[] f = why.split(":"); Object[] n = new Object[f.length - 1];
    for (int i = 1; i < f.length; i++) n[i - 1] = Integer.parseInt(f[i]);
    if (!I18n.has(f[0])) return null;
    return I18n.t(f[0], n);
  }
}
