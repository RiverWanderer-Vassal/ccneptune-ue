// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Game;
import ccnepue.engine.Scenario;
import ccnepue.engine.ScenarioWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

/**
 * Save scenario and the special-rules filter: every scenario given, saved as one of the player's own (ScenarioWriter),
 * reads back with the same ships, Leaders, terrain and rules, is listed as saved, and keeps its rule types; the rule
 * types of the module's scenarios are the ones their lines play. Args: scenario files.
 */
public final class MyScenariosTest {
  public static void main(String[] a) throws Exception {
    int fails = 0, n = 0;
    Map<String, Set<String>> want = new HashMap<>();
    want.put("N01", new HashSet<>());
    want.put("N02", new HashSet<>(Arrays.asList("CORVUS", "TRANSPORT", "OPT:TOWING_SLOW")));
    want.put("N05", new HashSet<>(Arrays.asList("EXIT")));
    for (String f : a) {
      String text = new String(Files.readAllBytes(Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8);
      Scenario s = Scenario.parse(text); Game g = new Game(s, new Random(1));
      String out = ScenarioWriter.write(g, "U20261229120000", "Copy of " + s.name, "Tester");
      Scenario t = Scenario.parse(out); Game h = new Game(t, new Random(1));
      List<String> p1 = ScenarioWriter.pieceLines(g), p2 = ScenarioWriter.pieceLines(h);
      List<String> why = new ArrayList<>();
      if (!p1.equals(p2)) why.add("pieces differ");
      if (!ScenarioWriter.saved(t) || ScenarioWriter.saved(s)) why.add("saved " + ScenarioWriter.saved(t) + "/" + ScenarioWriter.saved(s));
      if (!t.terrain.equals(s.terrain)) why.add("terrain differs");
      if (!t.specialRules.equals(s.specialRules)) why.add("rules differ");
      if (!t.options.equals(s.options)) why.add("options differ");
      if (!RuleTypes.of(t).equals(RuleTypes.of(s))) why.add("rule types " + RuleTypes.of(t) + " vs " + RuleTypes.of(s));
      Set<String> w = want.get(s.code);
      if (w != null && !new HashSet<>(RuleTypes.of(s)).equals(w)) why.add("rule types " + RuleTypes.of(s) + ", want " + w);
      if (w != null) for (String k : w) if (!RuleTypes.matches(s, k) || !RuleTypes.matches(s, "cat:" + RuleTypes.category(k))) why.add("filter misses " + k);
      if (RuleTypes.matches(s, "NOT_A_RULE")) why.add("filter matches nonsense");
      n++;
      if (!why.isEmpty()) { fails++; System.out.println("FAIL " + s.code + ": " + why); }
    }
    System.out.println(fails == 0 ? "MY SCENARIOS ALL OK (" + n + ")" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
