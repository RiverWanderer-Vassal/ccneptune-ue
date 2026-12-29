// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

/**
 * What a game tells the tournament code (the seam: core never holds a game's rules). Sides are written in a schedule
 * as TOP or BOTTOM, the scenario's two sides as the game's {@code ccue.engine.Side} names them.
 */
public interface TournamentRules {
  /** The game's id as schedules name it: CCN, CCA, CCM, CCSB. */
  String game();
  /** The module's version, e.g. "0.0.42" (a schedule's minVersion is checked against it). */
  String version();
  /** Is there a playable scenario with this code? */
  boolean hasScenario(String code);
  /** The scenario's name in the player's language, or the code. */
  String scenarioName(String code);
  /** The name of a scenario's side ("TOP" or "BOTTOM") in the player's language, e.g. "Lancastrian". */
  String sideName(String code, String side);
  /** Does the game know this option key (a schedule's standard.options)? */
  boolean knowsOption(String key);
}
