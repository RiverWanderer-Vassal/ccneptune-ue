// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.util.Random;

/** The bot before the far-pull fix (ships far from the enemy stayed put), for paired matches: --vs ccnepue.engine.HeuristicBotNoFarPull. */
public final class HeuristicBotNoFarPull implements ccue.ai.Bot<Game, Action> {
  private final HeuristicBot in = new HeuristicBot();
  public HeuristicBotNoFarPull() { in.farPull = false; }
  public Action choose(Game g, Random r) { return in.choose(g, r); }
  public String reason() { return in.reason(); }
}
