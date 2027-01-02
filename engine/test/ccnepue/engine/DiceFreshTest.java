// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.nio.file.*;
import java.util.*;

/**
 * No fixed dice (2 Jan 2027, found in Napoleonics 0.1.545 and Medieval):
 *  1. A step tried on a copy first (the computer's "does this end my turn?", a double-click's skip) keeps none of the
 *     copy's dice: Game.endsTurnIfApplied tries a fresh copy of the action. Tried the old way (the action itself on the
 *     copy), every such step rolled the copy's fixed seed; the test shows that too, so it can tell the two apart.
 *  2. A live game rebuilt from its record (open, Back, Reset, a state received) rolls with real chance after
 *     Game.liveDice: two rebuilds of the same position roll differently. Without it, both roll the same.
 *   java -cp out ccnepue.engine.DiceFreshTest [scenarios dir]
 */
public final class DiceFreshTest {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } System.out.println((ok ? "ok    " : "      ") + what); }

  public static void main(String[] args) throws Exception {
    Path dir = Paths.get(args.length > 0 ? args[0] : "engine/src/ccnepue/scenarios");
    String text = new String(Files.readAllBytes(dir.resolve("N01.txt")), java.nio.charset.StandardCharsets.UTF_8);
    // 1. a trial on a copy, then the real step
    int[] now = trials(text, false), old = trials(text, true);
    check(now[0] >= 20 && now[1] == now[0], "tried on a copy first: " + now[0] + " rolling steps, " + now[1] + " different seeds");
    check(old[1] < old[0], "the old way (the action itself on the copy) repeats: " + old[0] + " rolling steps, only " + old[1] + " different seeds");
    // 2. rebuilt from the record
    check(!rebuiltRolls(text, true).equals(rebuiltRolls(text, true)), "two rebuilds with liveDice roll differently");
    check(rebuiltRolls(text, false).equals(rebuiltRolls(text, false)), "two rebuilds without it roll the same (what liveDice cures)");
    System.out.println(fails == 0 ? "DiceFreshTest ALL OK (" + oks + ")" : "DiceFreshTest FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }

  static Game started(String text, long seed) {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>()); return g;
  }

  /** Play 400 steps at random, each tried on a copy first; the rolling steps and their different seeds. */
  static int[] trials(String text, boolean oldWay) {
    Game g = started(text, 7); RandomPlayer rp = new RandomPlayer(new Random(11));
    int rolled = 0; Set<String> seeds = new HashSet<>();
    for (int i = 0; i < 400 && g.phase() != Game.Phase.OVER; i++) {
      Action a = rp.choose(g); if (a == null) break;
      if (oldWay) { try { Game c = Game.replay(g.scenario, g.encodedHistory()); c.apply(a); } catch (RuntimeException e) { } }
      else { try { g.endsTurnIfApplied(a); } catch (RuntimeException e) { } }
      try { g.applyRecorded(a); } catch (RuntimeException e) { continue; }
      if (a.seed() != null && a.provenance() == 'L') { rolled++; seeds.add(a.seed()); }
    }
    return new int[] { rolled, seeds.size() };
  }

  /** Rebuild a game 60 steps in from its record and play on until 5 steps have rolled; their seeds. */
  static List<String> rebuiltRolls(String text, boolean live) {
    Game g = started(text, 3); RandomPlayer rp = new RandomPlayer(new Random(5));
    for (int i = 0; i < 60 && g.phase() != Game.Phase.OVER; i++) g.apply(rp.choose(g));
    Game r = Game.replay(g.scenario, g.encodedHistory()); if (live) r.liveDice();
    RandomPlayer rp2 = new RandomPlayer(new Random(9)); List<String> seeds = new ArrayList<>();
    for (int i = 0; i < 200 && seeds.size() < 5 && r.phase() != Game.Phase.OVER; i++) {
      Action a = rp2.choose(r); if (a == null) break;
      r.apply(a); if (a.seed() != null) seeds.add(a.seed());
    }
    return seeds;
  }
}
