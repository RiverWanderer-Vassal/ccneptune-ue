// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import ccnepue.engine.Types.Kind;
import java.nio.file.*;
import java.util.*;

/**
 * The CCA bot's habits, bot against bot, counted as the tournament-log reader counts players' (the core thread's
 * cca_stats.py): Command cards played, attack targets by blocks and arm, Close Combat on light units evaded, First
 * Strike, turns per side.
 *
 *   java -cp <classes> ccnepue.engine.BotStats [games per scenario] [--scen all|<code>,...] [--dir engine/src/ccnepue/scenarios]
 */
public final class BotStats {
  static final Set<Kind> LIGHT = EnumSet.of(Kind.LS);
  static boolean noRange(Kind k) { return k.range == 0; }
  public static void main(String[] a) throws Exception {
    int n = 1; String scen = "all", dir = "engine/src/ccnepue/scenarios";
    for (int i = 0; i < a.length; i++) { if (a[i].equals("--scen")) scen = a[++i]; else if (a[i].equals("--dir")) dir = a[++i]; else n = Integer.parseInt(a[i]); }
    Set<String> want = scen.equals("all") ? null : new HashSet<>(Arrays.asList(scen.split(",")));
    AiRules rules = new AiRules();
    Map<String, Integer> cards = new TreeMap<>(); int[] blocks = new int[5]; Map<String, Integer> pairs = new TreeMap<>(), byAtt = new TreeMap<>();
    int[] ev = new int[2]; int[] fs = { 0 }, close = { 0 }; List<Integer> turns = new ArrayList<>(); int games = 0;
    List<Path> files = new ArrayList<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(Paths.get(dir), "*.txt")) { for (Path p : ds) if (!p.getFileName().toString().contains(".notes")) files.add(p); }
    Collections.sort(files);
    for (Path f : files) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(f), "UTF-8"));
      if ((want != null && !want.contains(sc.code)) || !sc.ready()) continue;
      for (int i = 0; i < n; i++) {
        Game g = new Game(sc, new Random(500 + i)); try { g.start(Collections.emptySet()); } catch (RuntimeException e) { break; }
        if (g.board.isEpic()) break;
        Map<Side, Bot<Game, Action>> seats = new EnumMap<>(Side.class); Map<Side, Random> rand = new EnumMap<>(Side.class);
        for (Side s : Side.values()) { seats.put(s, new Guard<>(rules, new HeuristicBot())); rand.put(s, new Random(77 + i + 13 * s.ordinal())); }
        boolean[] pending = { false };
        Match.Outcome o = Match.play(rules, g, seats, rand, 20000, EnumSet.allOf(Side.class), (gg, s, act, why) -> {
          switch (act.type) {
            case PLAY_CARD: { Card c = Card.valueOf(act.arg(0)); cards.merge(c.title, 1, Integer::sum); if (c == Card.ARCHERS) fs[0]++; break; }
            case RESPOND: if (act.arg(0).startsWith("ARCHERS")) fs[0]++; if (pending[0] && "EVADE".equals(act.arg(0))) { ev[0]++; pending[0] = false; } break;
            case ATTACK: case COMBAT_DONE: {
              if (pending[0]) { ev[1]++; pending[0] = false; }
              if (act.type == Action.Type.COMBAT_DONE) break;
              Piece at = gg.piece(act.intArg(0)); Piece t = Combat.enemyAt(gg, Board.parse(act.arg(1)), at.side);
              if (t == null || t.isLeader()) break;
              blocks[Math.min(4, t.blocks)]++;
              String aa = at.kind.foot ? "FOOT" : "MOUNTED", ta = t.kind.foot ? "FOOT" : "MOUNTED";
              pairs.merge(aa + " -> " + ta, 1, Integer::sum); byAtt.merge(aa, 1, Integer::sum);
              if (noRange(at.kind) && Board.distance(at.hex, t.hex) == 1) { close[0]++; if (LIGHT.contains(t.kind)) pending[0] = true; }
              break;
            }
            default:
          }
        });
        if (pending[0]) ev[1]++;
        games++; turns.add(o.turns / 2);
      }
    }
    Collections.sort(turns); int tot = 0; for (int v : cards.values()) tot += v; int att = blocks[1] + blocks[2] + blocks[3] + blocks[4];
    System.out.printf("games %d; turns per side median %d%n%nCommand cards played:%n", games, turns.isEmpty() ? 0 : turns.get(turns.size() / 2));
    final int T = tot; cards.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).forEach(e -> System.out.printf("  %-32s %5d  %5.1f%%%n", e.getKey(), e.getValue(), 100.0 * e.getValue() / T));
    System.out.printf("%nAttacks %d; target blocks: 1: %.0f%%, 2: %.0f%%, 3: %.0f%%, 4: %.0f%%%n", att, 100.0 * blocks[1] / att, 100.0 * blocks[2] / att, 100.0 * blocks[3] / att, 100.0 * blocks[4] / att);
    System.out.println("Attacks by attacker arm -> target arm (share of that attacker's attacks):");
    pairs.forEach((k, v) -> System.out.printf("  %s: %.0f%%%n", k, 100.0 * v / byAtt.get(k.split(" ")[0])));
    System.out.printf("%nClose Combat (attacker without missiles) on a light unit: evaded %d, stood %d (%.0f%% evaded)%n", ev[0], ev[1], 100.0 * ev[0] / Math.max(1, ev[0] + ev[1]));
    System.out.printf("First Strike played: %d (%.1f per 100 sure Close Combats)%n", fs[0], 100.0 * fs[0] / Math.max(1, close[0]));
  }
}
