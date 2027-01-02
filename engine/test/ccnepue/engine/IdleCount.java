// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.ai.*; import ccue.engine.Side; import java.nio.file.*; import java.util.*;
/** New v old far-pull bot: per side, side-turns with units ordered and none moved or battling ("idle orders"), in the
 *  first 3 side-turns and overall; attacks per side-turn; wins. */
public final class IdleCount { public static void main(String[] a) throws Exception {
  int n = Integer.parseInt(a[0]); AiRules rules = new AiRules();
  long[][] s = new long[2][6]; int[] w = new int[2];   // turns, idle, early turns, early idle, attacks, moves
  for (String code : new String[]{"N01", "N02", "N05"}) {
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccnepue/scenarios", code + ".txt")), "UTF-8"));
    for (Side ns : Side.values()) for (int i = 0; i < n; i++) {
      long seed = 1000L * (i + 1) + ns.ordinal() + 31L * code.hashCode();
      Game g = new Game(sc, new Random(seed)); g.start(new TreeSet<>());
      HeuristicBot nb = new HeuristicBot(), ob = new HeuristicBot(); ob.farPull = false;
      Map<Side, Bot<Game, Action>> seats = new EnumMap<>(Side.class); seats.put(ns, new Guard<>(rules, nb)); seats.put(ns.other(), new Guard<>(rules, ob));
      Map<Side, Random> rand = new EnumMap<>(Side.class); rand.put(Side.TOP, new Random(seed * 7919 + 13)); rand.put(Side.BOTTOM, new Random(seed * 104729 + 3));
      final int[][] cur = new int[2][3]; final int[] turns = new int[2];   // orders, moves, attacks this side-turn
      Match.Watcher<Game, Action> wt = (gg, sd, act, why) -> {
        if (sd == null || act == null) return; int k = sd == ns ? 0 : 1;
        switch (act.type) {
          case PLAY_CARD: cur[k][0] = cur[k][1] = cur[k][2] = 0; break;
          case ORDER: cur[k][0]++; break;
          case MOVE: cur[k][1]++; s[k][5]++; break;
          case ATTACK: cur[k][2]++; s[k][4]++; break;
          case MOVES_DONE: s[k][0]++; turns[k]++; boolean idle = cur[k][0] >= 2 && cur[k][1] == 0; if (idle) s[k][1]++; if (turns[k] <= 3) { s[k][2]++; if (idle) s[k][3]++; } break;
          default:
        }
      };
      Match.Outcome o = Match.play(rules, g, seats, rand, 20000, EnumSet.noneOf(Side.class), wt);
      if (o.over) w[o.winner == ns ? 0 : 1]++;
    }
  }
  for (int k = 0; k < 2; k++) System.out.printf(Locale.ROOT, "%s: won %d, side-turns %d, idle orders %d (%.1f%%), first 3 side-turns idle %d of %d (%.1f%%), attacks %.2f, moves %.2f per side-turn%n",
    k == 0 ? "new" : "old", w[k], s[k][0], s[k][1], 100.0 * s[k][1] / s[k][0], s[k][3], s[k][2], 100.0 * s[k][3] / s[k][2], s[k][4] / (double) s[k][0], s[k][5] / (double) s[k][0]);
}}
