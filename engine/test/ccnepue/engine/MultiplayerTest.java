// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.GameError;

import java.nio.file.*;
import java.util.*;

/**
 * Epic team play: random games at 4, 6 and 8 players in which every step is taken by a player holding a seat allowed
 * to take it (Seats), with some positions left empty (the Overall Commander covers them). Fails if a decision arises
 * that no seated player can answer, if a step is accepted from the wrong seat, or if a replay differs.
 * Args: games-per-count scenario-files...
 */
public final class MultiplayerTest {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]), total = 0, fails = 0, notes = 0, allots = 0;
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int n : new int[] { 4, 6, 8 }) for (int k = 0; k < games; k++) {
        total++;
        Random r = new Random(k * 104729L + i * 31 + n);
        Game g = new Game(sc, r);
        RandomPlayer pl = new RandomPlayer(r);
        // positions present per side (the Overall Commander always; a Field General now and then absent)
        String pos = Seats.positions(n);
        Map<Side, String> present = new EnumMap<>(Side.class);
        for (Side s : Side.values()) { StringBuilder b = new StringBuilder("O"); for (char p : pos.substring(1).toCharArray()) if (k % 3 != 0 || r.nextInt(3) > 0) b.append(p); present.put(s, b.toString()); }
        try {
          g.start(new TreeSet<>(Collections.singleton("PLAYERS:" + n)));
          if (Seats.players(g) != n) throw new IllegalStateException("players " + Seats.players(g));
          int steps = 0, rejects = 0;
          while (g.phase() != Game.Phase.OVER && steps < 30000) {
            Decision d = g.decision();
            Side s = d.side;
            String here = present.get(s), empty = "";
            for (char p : pos.toCharArray()) if (here.indexOf(p) < 0) empty += p;
            List<Character> who = new ArrayList<>();
            for (char p : here.toCharArray()) if (Seats.meets(Seats.effective(n, p, empty), Seats.forDecision(g, d))) who.add(p);
            if (who.isEmpty()) throw new IllegalStateException("nobody may answer " + d);
            Action x = null; char by = 'O';
            for (int tries = 0; tries < 400 && x == null; tries++) {
              by = who.get(r.nextInt(who.size()));
              String seats = Seats.effective(n, by, empty);
              if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && by != 'O' && r.nextInt(40) == 0) {
                x = new Action(Action.Type.NOTE, "READY", s.name(), String.valueOf(by)); notes++; break;
              }
              Action c = pl.choose(g);
              if (allowed(g, d, c, seats)) x = c;
            }
            if (x == null) throw new IllegalStateException("no seat found a step for " + d);
            if (x.type == Action.Type.ALLOT) allots++;
            try { g.apply(x); rejects = 0; } catch (GameError e) { if (++rejects > 200) throw new IllegalStateException("stuck at " + d + " last " + x + ": " + e.getMessage()); continue; }
            steps++;
            Soak.check(g);
          }
          if (g.phase() != Game.Phase.OVER) throw new IllegalStateException("did not finish (turn " + g.turn() + ", " + g.decision() + ")");
          Game rep = Game.replay(sc, g.encodedHistory());
          if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs");
        } catch (Throwable e) {
          fails++;
          System.out.println("FAIL " + sc.code + " " + n + " players game " + k + ": " + e);
          if (fails <= 3) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 20); j < l.size(); j++) System.out.println("   " + l.get(j)); }
        }
      }
    }
    System.out.println("notes " + notes + ", allotments " + allots);
    System.out.println(fails == 0 ? "ALL " + total + " TEAM GAMES OK" : fails + " of " + total + " FAILED");
    if (fails > 0) System.exit(1);
    System.out.println("ALL OK");   // core v0.226.0 tools/test-all.sh
  }

  /** Would the interface let a holder of these seats take this step? */
  static boolean allowed(Game g, Decision d, Action x, String seats) {
    switch (x.type) {
      case ORDERS_DONE: case MOVES_DONE: case COMBAT_DONE: return Seats.meets(seats, Seats.toFinish(g, d));
      case ORDER: case UNORDER: case MOVE: case ATTACK: case SELECT_PIECE: {
        Piece p = g.piece(x.intArg(0));
        return Seats.pieceOk(g, d, p, seats);
      }
      case DECLINE:
        if (d.kind == Decision.Kind.EPIC_PLAY) return seats.indexOf('O') >= 0;
        return Seats.meets(seats, Seats.forDecision(g, d));
      default: return Seats.meets(seats, Seats.forDecision(g, d));
    }
  }
}
