// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * The CCA bot measured with core's harness ({@code ccue.ai.Match}): the bot on each side in turn against an opponent,
 * in every ready standard-board scenario given (or all of them). Every game must end and replay identically.
 *
 *   java -cp <classes> ccnepue.engine.BotMatch [games per scenario and side, default 2] [--scen all|<code>,<code>...]
 *        [--vs random|<ccue.ai.Bot class with a no-argument constructor>] [--opts A,B] [--dir engine/src/ccnepue/scenarios]
 */
public final class BotMatch {
  public static void main(String[] a) throws Exception {
    int n = 2; String scen = "all", vs = "random", dir = "engine/src/ccnepue/scenarios"; Set<String> opts = new TreeSet<>();
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--scen")) scen = a[++i]; else if (a[i].equals("--vs")) vs = a[++i]; else if (a[i].equals("--dir")) dir = a[++i];
      else if (a[i].equals("--opts")) { for (String o : a[++i].split(",")) if (!o.isBlank()) opts.add(o.trim()); }
      else n = Integer.parseInt(a[i]);
    }
    Set<String> want = scen.equals("all") ? null : new HashSet<>(Arrays.asList(scen.split(",")));
    AiRules rules = new AiRules(); Match.Tally t = new Match.Tally(); Map<String, int[]> per = new TreeMap<>(); Map<String, Integer> reasons = new TreeMap<>();
    long t0 = System.currentTimeMillis(); int skipped = 0;
    List<Path> files = new ArrayList<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(Paths.get(dir), "*.txt")) { for (Path p : ds) if (!p.getFileName().toString().contains(".notes")) files.add(p); }
    Collections.sort(files);
    for (Path f : files) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(f), "UTF-8"));
      if (want != null && !want.contains(sc.code)) continue;
      if (!sc.ready()) { skipped++; continue; }
      for (Side botSide : Side.values()) for (int i = 0; i < n; i++) {
        long seed = 1000L * (i + 1) + botSide.ordinal() + 31L * sc.code.hashCode();
        Game g = new Game(sc, new Random(seed));
        try { g.start(opts); } catch (RuntimeException e) { System.out.println("  CANNOT START " + sc.code + ": " + e); break; }
        if (g.board.isEpic()) break;   // the first-level bot is for the standard game
        Bot<Game, Action> bot = new Guard<>(rules, new HeuristicBot());
        Bot<Game, Action> opp = vs.equals("random") ? Bot.random(rules) : new Guard<>(rules, (Bot<Game, Action>) Class.forName(vs).getDeclaredConstructor().newInstance());
        Map<Side, Bot<Game, Action>> seats = new EnumMap<>(Side.class); seats.put(botSide, bot); seats.put(botSide.other(), opp);
        Map<Side, Random> rand = new EnumMap<>(Side.class); rand.put(Side.TOP, new Random(seed * 7919 + 13)); rand.put(Side.BOTTOM, new Random(seed * 104729 + 3));
        Match.Outcome o = Match.play(rules, g, seats, rand, 20000, EnumSet.of(botSide), (gg, s, act, why) -> {
          if (s == botSide && why != null && !why.isEmpty()) reasons.merge(why.replaceAll("[ (].*", ""), 1, Integer::sum);
        });
        t.add(o, botSide, sc.code + " bot " + botSide + " seed " + seed);
        int[] r = per.computeIfAbsent(sc.code, k -> new int[2]); r[1]++; if (o.over && o.winner == botSide) r[0]++;
      }
    }
    int shown = 0;
    for (Map.Entry<String, int[]> e : per.entrySet()) if (e.getValue()[0] < e.getValue()[1] && shown++ < 40) System.out.printf("%-6s bot won %d/%d%n", e.getKey(), e.getValue()[0], e.getValue()[1]);
    for (String p : t.problems) System.out.println("  " + p);
    System.out.println("scenarios " + per.size() + " (not ready: " + skipped + "); " + t.report("CCA HeuristicBot", vs) + String.format(Locale.ROOT, " (%.0f s)", (System.currentTimeMillis() - t0) / 1000.0));
    System.out.println("random fallbacks by decision: " + t.fallbackKinds);
    System.out.println("bot's choices: " + reasons);
    if (!t.clean()) System.exit(1);
  }
}
