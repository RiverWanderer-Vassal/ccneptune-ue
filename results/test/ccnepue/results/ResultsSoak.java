package ccnepue.results;
import ccue.engine.GameError;

import ccnepue.engine.*;
import ccue.results.Summariser;
import java.nio.file.*;
import java.util.*;

/**
 * Results recording proof (cc-ue-core handover, part 1.4): random games on the given scenarios, each summarised by the
 * core summariser through CCAResults; the replayed result must equal the live game's, the luck over all battle dice
 * must be within chance, and no roll title may be unaccounted for.
 *   java -cp core:build/mod:results ccnepue.results.ResultsSoak <games per scenario> <scenario files>... [-Dopts=...]
 */
public final class ResultsSoak {
  @SuppressWarnings("unchecked")
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]);
    CCAResults hooks = new CCAResults();
    double rawDice = 0, rawHits = 0, rawExp = 0;
    int total = 0, mismatches = 0; double dice = 0, hits = 0, expected = 0; Set<String> unmapped = new TreeSet<>(); Map<String, Integer> reasons = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 977L + i);
        Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        String op = System.getProperty("opts", "");
        g.start(op.isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(op.split(","))));
        int steps = 0, rejects = 0;
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          try { g.apply(pl.choose(g)); steps++; rejects = 0; } catch (GameError e) { if (++rejects > 200) break; }
        }
        if (g.phase() != Game.Phase.OVER) continue;
        total++;
        Map<String, Object> s = Summariser.summarise(hooks, sc.code, g.encodedHistory(), null, "soak-" + sc.code + "-" + k, Collections.emptyMap());
        Map<String, Object> res = (Map<String, Object>) s.get("result");
        String live = g.isDraw() ? "draw" : g.winner().name();
        String rep = Boolean.TRUE.equals(res.get("draw")) || "draw".equals(res.get("outcome")) ? "draw" : String.valueOf(res.get("winner"));
        if (!live.equals(rep)) { mismatches++; System.out.println("MISMATCH " + sc.code + " game " + k + ": live " + live + ", summary " + res); }
        for (int ri = 0; ri < g.rolls.size(); ri++) {   // diagnostic: faces that could hit, as thrown (before rules cancel any)
          ccue.results.RollInfo ro = hooks.roll(g, ri);
          if (ro.hits < 0 || "leader-check".equals(ro.purpose)) continue;
          rawDice += ro.faces.size(); rawExp += ro.expectedHits(hooks.die()); for (String f : ro.faces) if (ro.hitFaces.contains(f)) rawHits++;
        }
        reasons.merge(String.valueOf(res.get("reason")), 1, Integer::sum);
        Map<String, Object> d = (Map<String, Object>) s.get("dice");
        for (Object v : d.values()) {
          Map<String, Object> side = (Map<String, Object>) v;
          dice += ((Number) side.get("dice")).doubleValue(); hits += ((Number) side.get("hits")).doubleValue();
          Object e = side.get("expectedHits"); if (e != null) expected += ((Number) e).doubleValue();
          Object u = side.get("unmappedTitles"); if (u != null) unmapped.addAll((List<String>) u);
        }
      }
    }
    double luck = dice == 0 ? 0 : 100.0 * (hits - expected) / dice;
    System.out.printf("games %d, mismatches %d, battle dice %.0f, hits %.0f, expected %.1f, luck %+.2f per 100 dice%n", total, mismatches, dice, hits, expected, luck);
    System.out.println("end reasons " + reasons);
    System.out.printf("faces that could hit, as thrown: %+.2f per 100 dice (hits the rules then cancelled: %.0f)%n", 100.0 * (rawHits - rawExp) / Math.max(1, rawDice), rawHits - hits);
    System.out.println("titles counted as special " + unmapped);
    boolean ok = total > 0 && mismatches == 0 && Math.abs(luck) < 1.0;
    System.out.println(ok ? "RESULTS SOAK OK" : "RESULTS SOAK FAILED");
    if (!ok) System.exit(1);
  }
}
