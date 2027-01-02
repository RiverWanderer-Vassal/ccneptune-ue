// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import java.nio.file.*; import java.util.*;
/** Rules notes (core RulesNote): never a reason for a legal move or battle, and a reason for every refused empty hex or enemy (random games).
 *  java -cp "build/test:build/mod:$V/*" ccnepue.engine.RulesNoteTest engine/src/ccnepue/scenarios/N0*.txt */
public class RulesNoteTest { public static void main(String[] a) throws Exception {
  int bad = 0, notes = 0, refused = 0; Map<String,Integer> keys = new TreeMap<>();
  for (String f : a) { Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8"));
   for (int k = 0; k < 5; k++) { Random r = new Random(k); Game g = new Game(sc, r); g.start(); RandomPlayer pl = new RandomPlayer(r); int rej = 0;
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && rej < 200; i++) {
      Decision d = g.decision();
      if (d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) for (int id : d.pieces) { Piece p = g.piece(id); if (p.hex == null) continue;
        Map<Board.Hex,Integer> dest = g.destinations(p); List<Board.Hex> tg = g.targets(p);
        for (Board.Hex h : g.board.allHexes()) {
          String w = d.kind == Decision.Kind.MOVE ? (g.unitAt(h) == null && g.leaderAt(h) == null ? g.whyNot(p, h) : null) : g.whyNoAttack(p, h);
          boolean legal = d.kind == Decision.Kind.MOVE ? dest.containsKey(h) : tg.contains(h);
          if (legal && w != null) { bad++; if (bad < 5) System.out.println("BAD " + w + " " + p + " " + h); }
          if (!legal && !h.equals(p.hex) && (d.kind == Decision.Kind.MOVE ? g.unitAt(h) == null && g.leaderAt(h) == null : Combat.enemyAt(g, h, p.side) != null)) { refused++; if (w != null) { notes++; keys.merge(w.replaceAll(":.*",""), 1, Integer::sum); } }
        } }
      Action x = pl.choose(g); try { g.apply(x); rej = 0; } catch (RuntimeException e) { rej++; } } } }
  if (bad > 0 || notes < refused) { System.out.println("RulesNoteTest FAILED: bad " + bad + ", refused " + refused + ", with a note " + notes); System.exit(1); }
  System.out.println("RulesNoteTest ALL OK: refused " + refused + ", every one with a note " + keys); if (false) System.out.println("bad " + bad + ", refused " + refused + ", with a note " + notes + " " + keys);
}}
