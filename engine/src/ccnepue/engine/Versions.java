// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.util.*;

/**
 * Which module a game needs (core RuleVersions, v0.249.0; standards "Module versions"): every start option with the
 * release that brought it in, and the overrides a game's record may use. A game records the highest, never above the
 * module that made it, so an older module refuses it in plain words instead of playing a rule the old way. The list
 * was the module's minVersion until 0.0.103; COMBAT_ENDS and BB_ASK (0.0.96), HANDS_PROOF (0.0.14), SIGNIN (0.0.98)
 * and TOURNAMENT (0.0.63) were added then (the architecture review, 2 Jan 2027). Test: engine VersionsTest.
 */
public final class Versions {
  private Versions() { }
  public static final ccue.engine.RuleVersions RULES = new ccue.engine.RuleVersions("0.0.1")
      .option(HiddenHands.OPTION, "0.0.13")
      .option(HiddenHands.PROOF, "0.0.14")        // deals signed with their place in the game
      .option(HiddenHands.ROLLS, "0.0.99")        // each card tied to the dice rolled so far
      .option(Combat.AUTO_IGNORE, "0.0.43")
      .option(Game.END_DRAW, "0.0.49").option(Game.TOUCH_MOVE, "0.0.49")
      .option(Combat.FEWEST_IGNORE, "0.0.54")
      .option("TOURNAMENT", "0.0.63")             // Neptune's tournaments
      .option(Game.CONFIRM_ROLLS, "0.0.66")
      .option(Orders.NONE_ON_BOARD, "0.0.82")
      .option(Combat.KNOWN_CARDS, "0.0.90")
      .option(Combat.ENDS_ITSELF, "0.0.96").option(Combat.BB_ASK, "0.0.96")
      .option("SIGNIN", "0.0.98")                 // both players signed in with Discord (core FairPlaySignIn.OPTION)
      .option(CatchUp.OPTION, "0.0.102")
      // from before the list began (the first public build, 0.0.6)
      .old(Game.SEEDED, "FS_PAUSE", "FS_FOG", "SOLO", "PLAYERS", "HISTORICAL_COMMAND", Game.OPTIONAL_RULES, "DICE", "AI")
      .other("override", "MANUAL", "0.0.50").other("override", "ORDER", "0.0.50").other("override", "DRAW", "0.0.50").other("override", "DISCARD", "0.0.50");

  /** The oldest module that can play a game with this record, never above own (the module asking). */
  public static String needs(List<String> history, String own) {
    List<String> opts = new ArrayList<>(); List<String[]> others = new ArrayList<>();
    for (String a : history) {
      String[] w = a.split("\\|");
      if (a.startsWith("CONCEDE|START")) opts.addAll(Arrays.asList(w).subList(2, w.length));
      else if (a.startsWith("OVERRIDE|") && w.length > 1) others.add(new String[] { "override", w[1] });
    }
    return RULES.needs(opts, others, own);
  }
}
