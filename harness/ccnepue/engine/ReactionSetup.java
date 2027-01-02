// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import java.util.Random;

/** A close combat at the defender's reaction question, both Archers in the attacker's hand (harness ReactionTickCheck). */
public final class ReactionSetup {
  public static Game game() { return game(false); }
  /** defenderHolds: one Archers in the defender's hand instead of the attacker's two. */
  public static Game game(boolean defenderHolds) {
    Game g = new Game(Scenario.parse("code: T\nname: Test\nboard: 13 11\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\nunit: BOTTOM MS 6,6\nunit: TOP MS 6,5\n"), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|FS_PAUSE|KNOWN_CARDS"));
    for (Side sd : Side.values()) { g.hands.get(sd).removeIf(c -> c == Card.ARCHERS || c == Card.REINFORCED_RAMS); while (g.hands.get(sd).size() < 4) { Card c = g.deck.remove(0); if (c != Card.ARCHERS && c != Card.REINFORCED_RAMS) g.hands.get(sd).add(c); else g.deck.add(c); } }
    g.deck.removeIf(c -> c == Card.ARCHERS);
    if (defenderHolds) g.hands.get(Side.TOP).set(0, Card.ARCHERS);
    else { g.hands.get(Side.BOTTOM).set(1, Card.ARCHERS); g.hands.get(Side.BOTTOM).set(2, Card.ARCHERS); }
    Piece att = null; for (Piece p : g.pieces()) if (p.side == Side.BOTTOM) att = p;
    g.hands.get(Side.BOTTOM).set(0, Card.PROBE_CENTER); g.apply(new Action(Action.Type.PLAY_CARD, Card.PROBE_CENTER.name()));
    if (g.phase() == Game.Phase.ORDER && !att.ordered) g.apply(new Action(Action.Type.ORDER, "" + att.id)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    if (g.phase() == Game.Phase.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    g.apply(new Action(Action.Type.ATTACK, "" + att.id, "6,5"));
    return g;
  }
}
