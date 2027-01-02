// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.GameError;

import java.nio.file.*;
import java.util.*;

/** Random-game soak: every scenario given, N games each; invariants checked after every action; replays must match. */
public final class Soak {
  static int catchUps;
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]); int fails = 0, total = 0, skipped = 0; catchUps = 0;
    Map<String, int[]> results = new TreeMap<>();
    Map<String, Integer> hits = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready() && !"1".equals(System.getProperty("all"))) { skipped++; continue; }
      for (int k = 0; k < games; k++) {
        total++;
        Random r = new Random(k * 7919L + i);
        Game g = new Game(sc, r);
        RandomPlayer pl = new RandomPlayer(r);
        try {
          { String op = System.getProperty("opts", ""); g.start(op.isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(op.split(",")))); }
          int steps = 0, rejects = 0;
          while (g.phase() != Game.Phase.OVER && steps < 20000) {
            if (g.catchUpSide() != null && r.nextInt(3) == 0) {   // Catch-up now and then (CatchUp): it must start, play out and replay
              g.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", "soak")); catchUps++; steps++; check(g); continue;
            }
            Action x = pl.choose(g);
            try { g.apply(x); rejects = 0; }
            catch (GameError e) {   // a random choice the engine rejects: try another (as CCSB: stuck after 200 in a row)
              if (++rejects > 200) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage());
              continue;
            }
            steps++;
            check(g);
          }
          if (g.phase() != Game.Phase.OVER) throw new IllegalStateException("did not finish in " + steps + " steps (turn " + g.turn() + ", " + g.decision() + ")");
          String gp = System.getProperty("grep");
          if (gp != null) for (String l : g.log()) for (String kw : gp.split(",")) if (l.contains(kw)) hits.merge(sc.code + " '" + kw + "'", 1, Integer::sum);
          Game rep = Game.replay(sc, g.encodedHistory());
          if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs");
          int[] res = results.computeIfAbsent(sc.code, x -> new int[3]);
          res[g.isDraw() ? 2 : g.winner() == Side.TOP ? 0 : 1]++;
        } catch (Throwable e) {
          fails++;
          System.out.println("FAIL " + sc.code + " game " + k + ": " + e);
          if (fails <= 3) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 25); j < l.size(); j++) System.out.println("   " + l.get(j)); System.out.println("   decision: " + g.decision()); }
        }
      }
    }
    for (Map.Entry<String, int[]> e : results.entrySet()) System.out.println(e.getKey() + ": top " + e.getValue()[0] + ", bottom " + e.getValue()[1] + ", draw " + e.getValue()[2]);
    for (Map.Entry<String, Integer> e : hits.entrySet()) System.out.println("  log " + e.getKey() + ": " + e.getValue());
    System.out.println("Catch-ups played: " + catchUps);
    System.out.println("Scenarios not yet ready (TODOs): " + skipped);
    System.out.println(fails == 0 ? "ALL " + total + " GAMES OK" : fails + " of " + total + " FAILED");
    if (fails > 0) System.exit(1);
    System.out.println("ALL OK");   // core v0.226.0 tools/test-all.sh
  }
  static void check(Game g) {
    Set<Board.Hex> units = new HashSet<>(), leaders = new HashSet<>();
    for (Piece p : g.pieces()) {
      if (p.gone || (p.hex == null && p.reserve != null)) continue;
      if (p.hex == null || !g.board.onBoard(p.hex)) throw new IllegalStateException("off board " + p);
      if (g.board.impassable(p.hex)) throw new IllegalStateException("on impassable " + p);
      if (p.isLeader()) { if (!leaders.add(p.hex)) throw new IllegalStateException("two leaders " + p.hex); }
      else { if (!units.add(p.hex)) throw new IllegalStateException("two units " + p.hex); if (p.blocks < 1 || p.blocks > p.startBlocks) throw new IllegalStateException("blocks " + p); }
    }
  }
}
