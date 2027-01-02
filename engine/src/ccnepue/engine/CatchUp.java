// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Catch-up (core InGameRules "Catch-up: X completes its last turn", standard more.inGameRules; as CCN UE, Mark 3 Nov 2026
 * there): the side whose turn has just ended finishes what its last card still allowed, until the other side plays its
 * Command card. New games only (start option {@link #OPTION}, from 0.0.102).
 *
 * <p>NEPTUNE PICKS, PROVISIONAL (coordinator, 1 Jan 2027, on the thread's recommendations; to be shown to Mark, who has not
 * ruled yet). Each is kept easy to switch:
 * <ol>
 * <li>Catch-up at all, from the end of a side's turn until the other side plays its card: {@link #OPTION} in
 *     {@code Game.startAction} (drop it there to turn Catch-up off for new games). A ship that moved doesn't move again, a
 *     ship that battled doesn't battle again, an ordered ship stays ordered.</li>
 * <li>No further orders under cards whose orders come from dice, are automatic or are tied to a Leader:
 *     {@link #NO_MORE_ORDERS}; only ships already ordered may still act.</li>
 * <li>Swell or Squall drawn at the end of the turn stands during the catch-up (drawn face up, acted at once, NEP.Q18):
 *     {@link #WEATHER_STANDS}.</li>
 * <li>The end-of-turn draw stands (Scout's draw 2, keep 1 too); a catch-up never draws again: {@link #DRAW_STANDS}.</li>
 * <li>In a catch-up battle the other side may answer with Archers or Reinforced Rams as in any battle: nothing here
 *     stops it (the battle is an ordinary battle).</li>
 * <li>Online the other player agrees first: the start is an OVERRIDE, which the module sends to the opponent to agree.</li>
 * <li>Optional rules: none of Neptune's game options changes during a game ({@link #CHANGEABLE} is empty), so More… shows
 *     no Optional rules item.</li>
 * </ol>
 * 3 and 4 are the only ways that are built; the switches say so and refuse to be turned the other way without new code.
 */
public final class CatchUp {
  private CatchUp() {}
  /** Start option: Catch-up is offered in this game (new games from 0.0.102). */
  public static final String OPTION = "CATCH_UP";
  /** Pick 2: cards under which a catch-up gives no further orders. */
  public static final Set<Card> NO_MORE_ORDERS = Collections.unmodifiableSet(EnumSet.of(Card.BOARDING, Card.FIRE_ATTACK,
      Card.NEPTUNES_WRATH, Card.RALLY, Card.LEADERSHIP_ANY, Card.INSPIRED_LEFT, Card.INSPIRED_CENTER, Card.INSPIRED_RIGHT));
  /** Pick 3 (built only this way): weather drawn at the end of the turn stays in force during the catch-up. */
  public static final boolean WEATHER_STANDS = true;
  /** Pick 4 (built only this way): the end-of-turn draw stands; a catch-up draws nothing. */
  public static final boolean DRAW_STANDS = true;
  /** Pick 7: the game options a player may change during a game (none). */
  public static final List<String> CHANGEABLE = Collections.emptyList();

  /** May this card still give orders in a catch-up? Reply cards (Archers, Reinforced Rams played as a card) order nothing. */
  static boolean freeOrders(Card c) { return c != null && !Game.reply(c) && !NO_MORE_ORDERS.contains(c); }

  /** A side's turn as it ended: its card, the card's state and every piece's per-turn state. */
  static final class TurnRecord {
    final Side side; final int turn; final Card played, effective; final int command, leadershipLeader; final int[] symbolsLeft;
    final List<Types.Face> cardDice; final boolean oneUnitChoice;
    final Map<Integer, Piece> pieces = new TreeMap<>(); final Map<Integer, List<Board.Hex>> routes = new HashMap<>();
    TurnRecord(Game g) {
      side = g.active; turn = g.turn; played = g.played; effective = g.effective; command = g.command; leadershipLeader = g.leadershipLeader;
      symbolsLeft = g.symbolsLeft == null ? null : g.symbolsLeft.clone(); cardDice = new ArrayList<>(g.cardDice); oneUnitChoice = g.oneUnitChoice;
      for (Piece p : g.pieces) pieces.put(p.id, p.copy());
      for (Map.Entry<Integer, List<Board.Hex>> e : g.routes.entrySet()) routes.put(e.getKey(), new ArrayList<>(e.getValue()));
    }
  }

  /** Catch-up may start now: from the end of a side's turn until the other side plays its card, the start of that side's
   *  turn having changed nothing (no banner or objective scored by it). */
  static boolean available(Game g) {
    TurnRecord r = g.lastTurn;
    if (!g.options.contains(OPTION) || g.catchUp || r == null || g.solo != null || g.epic != null || g.anyManual()) return false;
    if (g.active == null || r.side != g.active.other() || r.turn != g.turn - 1 || !g.procs.isEmpty()) return false;
    if (g.phase != Game.Phase.CARD || g.decision == null || g.decision.kind != Decision.Kind.PLAY_CARD) return false;
    int[] now = startMark(g);
    return g.turnStartMark != null && Arrays.equals(now, g.turnStartMark);
  }
  /** What the start of a turn could change: both sides' banners and the objectives scored. */
  static int[] startMark(Game g) { return new int[] { g.banners.get(Side.TOP), g.banners.get(Side.BOTTOM), g.scored.size() }; }

  static void start(Game g, String reason) {
    TurnRecord r = g.lastTurn;
    g.catchUp = true; g.procs.clear();
    g.active = r.side; g.turn = r.turn;
    g.played = r.played; g.effective = r.effective; g.command = r.command; g.leadershipLeader = r.leadershipLeader;
    g.symbolsLeft = r.symbolsLeft == null ? null : r.symbolsLeft.clone(); g.cardDice.clear(); g.cardDice.addAll(r.cardDice); g.oneUnitChoice = r.oneUnitChoice;
    g.routes.clear(); for (Map.Entry<Integer, List<Board.Hex>> e : r.routes.entrySet()) g.routes.put(e.getKey(), new ArrayList<>(e.getValue()));
    g.turnRollStart = g.battleRollStart = g.rollsAtOrders = g.rolls.size();
    g.catchUpLocked.clear();
    for (Piece p : g.pieces) {
      Piece q = r.pieces.get(p.id);
      if (q != null) p.copyTurn(q); else p.resetTurn();
      p.cont = -1;
      if (p.moved > 0) p.moveDone = true;   // a ship that moved does not move again
      if (p.ordered || p.detached) g.catchUpLocked.add(p.id);   // nor is an ordered piece ordered again, or un-ordered
    }
    g.log("log.catchUpStart", g.active, g.played, reason);
    if (freeOrders(g.effective) && Orders.remaining(g) != 0) { g.phase = Game.Phase.ORDER; Orders.orderDecision(g); }
    else Moves.begin(g);
  }

  /** The catch-up's turn ends: no draw (pick 4), the other side's turn begins again on the battlefield as it is now. */
  static void end(Game g) {
    g.catchUp = false; g.catchUpLocked.clear(); g.procs.clear();
    g.lastTurn = new TurnRecord(g);   // a further catch-up starts from here
    g.log("log.catchUpEnd", g.active);
    g.active = g.active.other(); g.turn++;
    g.turnStart();
  }
}
