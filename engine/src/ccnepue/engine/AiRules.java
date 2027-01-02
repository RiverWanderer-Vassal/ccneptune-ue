// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Side;
import java.util.Random;

/** CCA as core's AI framework sees it ({@code ccue.ai.Rules}): the decision in hand, apply, history, the random player. */
public final class AiRules implements ccue.ai.Rules<Game, Action> {
  public Side toAct(Game g) { Decision d = g.decision(); return g.phase() == Game.Phase.OVER || d == null ? null : d.side; }
  public boolean over(Game g) { return g.phase() == Game.Phase.OVER; }
  public Side winner(Game g) { return g.isDraw() ? null : g.winner(); }
  public int turn(Game g) { return g.turn(); }
  public int historySize(Game g) { return g.historySize(); }
  public String decisionKey(Game g) { return String.valueOf(g.decision()); }
  public String decisionKind(Game g) { Decision d = g.decision(); return d == null ? "" : d.kind + (d.msg == null ? "" : " " + d.msg.key); }
  public void apply(Game g, Action a) { g.apply(a); }
  public Action random(Game g, Random r) { return new RandomPlayer(r).choose(g); }
  public boolean replaysIdentically(Game g) { return Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()); }
}
