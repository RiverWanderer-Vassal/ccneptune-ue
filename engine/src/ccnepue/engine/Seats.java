// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccnepue.engine.Types.*;
import java.util.*;

/**
 * Epic Ancients II team play (rules section 1, Number of Players): each army has an Overall Commander (O) and three Field
 * Generals, one for each section: Left (L), Center (C), Right (R). Eight players: four a side. Six: the Center Field
 * General is also the Overall Commander. Four: one player is the Left and Right Field General (position F), the other the
 * Overall Commander and Center Field General. Two (and every standard battle): one player holds every seat.
 *
 * <p>The engine stays one sequential game; this class says which seats may answer a decision and which seat commands a
 * piece. The interface lets a player act only through the seats he holds (Mark, 4 Nov 2026, as CCN UE): the Overall
 * Commander plays and keeps the cards and ends each phase; a Field General orders, moves and battles the units of his
 * section (a unit on a section line belongs to both), and answers for them when they are attacked. Seats with no player
 * are covered by the Overall Commander. The game option is {@code PLAYERS:n}.
 */
public final class Seats {
  private Seats() {}
  public static final String ALL = "OLCR";

  /** Players in this game (2, 4, 6 or 8); always 2 for a standard battle. */
  public static int players(Game g) {
    if (!g.board.isEpic()) return 2;
    for (String o : g.options()) if (o.startsWith("PLAYERS:")) {
      try { int n = Integer.parseInt(o.substring(8)); if (n == 4 || n == 6 || n == 8) return n; } catch (NumberFormatException e) { }
    }
    return 2;
  }
  /** The positions at each army's table for a player count: O, F (4 players), L, C, R. */
  public static String positions(int n) {
    switch (n) { case 4: return "OF"; case 6: return "OLR"; case 8: return "OLCR"; default: return "O"; }
  }
  /** The seats a position holds. */
  public static String held(int n, char pos) {
    if (n != 4 && n != 6 && n != 8) return ALL;
    switch (pos) {
      case 'O': return n == 8 ? "O" : "OC";
      case 'F': return n == 4 ? "LR" : "";
      case 'L': case 'R': return n >= 6 ? String.valueOf(pos) : "";
      case 'C': return n == 8 ? "C" : "";
      default: return "";
    }
  }
  /** The position that holds a seat. */
  public static char positionOf(int n, char seat) {
    for (char p : positions(n).toCharArray()) if (held(n, p).indexOf(seat) >= 0) return p;
    return 'O';
  }
  public static boolean meets(String a, String b) { for (char ch : a.toCharArray()) if (b.indexOf(ch) >= 0) return true; return false; }
  static String letters(EnumSet<Board.Flank> s) { return Epic.code(s); }
  static String letter(Board.Flank f) { return Epic.SECS[f.ordinal()]; }

  /** The Field General seats commanding a piece: the section(s) it was ordered in this turn, else the section(s) it
   *  stands in (seen from its own army); a piece off the battlefield: any seat. */
  public static String ofPiece(Game g, Piece p) {
    if (p.seat != null && !p.seat.isEmpty() && (p.ordered || p.detached)) return p.seat;
    if (p.hex == null) return ALL;
    return letters(g.board.flanks(p.hex, p.side));
  }

  /** The seats that may answer a decision ("" for nobody). */
  public static String forDecision(Game g, Decision d) {
    if (d == null || d.side == null) return "";
    if (players(g) <= 2) return ALL;
    switch (d.kind) {
      case EPIC_PLAY: case EPIC_KEEP: case EPIC_ALLOT: case PLAY_CARD: case PLACE_LEADER: case CHAMPION_BLOCK: return "O";
      case EPIC_INITIATIVE: return g.epic != null && g.epic.initSection != null ? letter(g.epic.initSection) : ALL;
      case ORDER: {
        Epic.Issue is = g.epic == null ? null : g.epic.current(g);
        return is == null || is.army ? ALL : letters(is.secs);
      }
      case SELECT_PIECE: return g.effective == Card.RALLY ? "O" : ALL;   // Epic Rally: the Overall Commander spreads the blocks
      case RESPOND: return "O" + subjectSeats(g, d);                       // First Strike comes from the Overall Commander's hand
      case RETREAT: case EVADE: case IGNORE_FLAGS: case ADVANCE: case BONUS_ATTACK: case LEADER_RETREAT: return subjectSeats(g, d);
      default: return ALL;
    }
  }
  private static String subjectSeats(Game g, Decision d) {
    if (d.subject <= 0) return ALL;
    Piece p = g.piece(d.subject);
    return ofPiece(g, p);
  }
  /** The seats that may end the decision's step (Done ordering, end movement, end battles). */
  public static String toFinish(Game g, Decision d) {
    if (d == null || d.side == null) return "";
    if (players(g) <= 2) return ALL;
    switch (d.kind) {
      case MOVE: case COMBAT: return "O";   // every seat reports Finished; the Overall Commander moves the game on
      case ORDER: { Epic.Issue is = g.epic == null ? null : g.epic.current(g); return is == null || is.army ? "O" : letters(is.secs); }
      default: return forDecision(g, d);
    }
  }
  /** May a holder of these seats act on this piece for this decision? */
  public static boolean pieceOk(Game g, Decision d, Piece p, String seats) {
    if (players(g) <= 2) return true;
    String fd = forDecision(g, d);
    if (!meets(seats, fd)) return false;
    switch (d.kind) {
      case MOVE: case COMBAT: return meets(seats, ofPiece(g, p));
      case ORDER: {
        String mine = ofPiece(g, p);
        Epic.Issue is = g.epic == null ? null : g.epic.current(g);
        if (is != null && !is.army) { StringBuilder b = new StringBuilder(); for (char ch : mine.toCharArray()) if (letters(is.secs).indexOf(ch) >= 0) b.append(ch); mine = b.length() == 0 ? mine : b.toString(); }
        return meets(seats, mine);
      }
      case SELECT_PIECE: return g.effective == Card.RALLY || meets(seats, ofPiece(g, p));
      default: return true;
    }
  }

  /** The seats a player holds: his position's seats, and (as Overall Commander) every seat nobody holds. */
  public static String effective(int n, char pos, String emptyPositions) {
    StringBuilder b = new StringBuilder(held(n, pos));
    if (pos == 'O') for (char e : emptyPositions.toCharArray()) b.append(held(n, e));
    return b.toString();
  }
}
