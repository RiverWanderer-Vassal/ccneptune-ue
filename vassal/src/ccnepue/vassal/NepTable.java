// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.*;
import ccnepue.ui.I18n;
import ccue.engine.Side;
import ccue.table.TableGame;
import java.util.*;
import java.util.function.Supplier;

/**
 * Neptune's fleets at the Table (core docs/table.md, as CCA UE's CcaTable): each fleet has one command, its Command
 * cards (the CiC seat), named after the scenario's commander, else after the fleet. Neptune has no Epic sections, so a
 * fleet is always one player's. The Vassal side he rides on is the fleet's roster side ("Top" / "Bottom"), so old saves
 * keep loading.
 */
final class NepTable implements TableGame {
  static final String CARDS = "CARDS";
  private final Supplier<Game> game;
  NepTable(Supplier<Game> game) { this.game = game; }

  @Override public List<Army> armies() {
    Game g = game.get(); List<Army> l = new ArrayList<>(); if (g == null) return l;
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      String fleet = I18n.side(g, s);
      l.add(new Army(s.name(), fleet, Collections.singletonList(new Command(CARDS, cicName(g.scenario, s, fleet), true))));
    }
    return l;
  }
  /** The fleet's seat: the scenario commander's name, else the fleet's own name. */
  static String cicName(Scenario sc, Side s, String fleet) {
    String c = sc.commander.get(s);
    return c != null && !c.trim().isEmpty() && !c.trim().equalsIgnoreCase("unknown") ? c.trim() : fleet;
  }
  @Override public String vassalSide(String army, Set<String> commands) {
    return Side.valueOf(army) == Side.TOP ? CCNepUEModule.ROSTER_TOP : CCNepUEModule.ROSTER_BOTTOM;
  }
}
