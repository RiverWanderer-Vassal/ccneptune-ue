// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.Action;
import ccnepue.engine.Game;
import ccnepue.engine.HeuristicBot;
import ccnepue.ui.I18n;
import ccue.ai.Bot;
import ccue.seat.SeatPlayer;
import ccue.seat.SeatPlayers;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

/**
 * Neptune's computer players, offered through core's computer seat (cc-ue-core v0.7.0, {@code ccue.seat}): one level,
 * Standard, played by the bot thread's {@link HeuristicBot} (rules-compliant: BotRulesSoak). Built into the full
 * module; a public build would leave this out, and the chooser then shows no Opponent choice.
 */
final class ComputerPlayers {
  private ComputerPlayers() { }
  static final String ID = "ccnepue-bots", VERSION = "1";
  static final String STANDARD = "STANDARD";

  static SeatPlayer<Game, Action> player(String moduleVersion) {
    LinkedHashMap<String, Supplier<Bot<Game, Action>>> levels = new LinkedHashMap<>();
    levels.put(STANDARD, HeuristicBot::new);
    return SeatPlayer.of(ID, VERSION, moduleVersion, levels, l -> I18n.t("ui.ai.level." + l));
  }
  /** Register the built-in players (once; a second call keeps the first). */
  static void registerBuiltIn(String moduleVersion) { SeatPlayers.register(player(moduleVersion), null); }
}
