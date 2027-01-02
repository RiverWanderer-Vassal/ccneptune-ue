// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * The computer opponent keeps the rules (bot thread, Mark 12 Nov 2026: "a rules compliant bot for Neptune"). The bot
 * only answers from the choices the engine offers, and the engine refuses anything else; this soak proves it: every
 * scenario in the folder (ready or not), the bot against itself and against random play on both sides, counting each
 * answer the engine refuses (must be 0), with every game ending and replaying identically. Re-run as each naval
 * milestone lands (rams, wind, crew): the bot's choices then meet the new rules.
 *
 *   java -cp <classes> ccnepue.engine.BotRulesSoak [games per scenario and pairing, default 10] [scenario folder]
 */
public final class BotRulesSoak {
  public static void main(String[] a) throws Exception {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 10; Path dir = Paths.get(a.length > 1 ? a[1] : "engine/src/ccnepue/scenarios");
    List<Path> files = new ArrayList<>(); try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "N*.txt")) { for (Path p : ds) files.add(p); }
    Collections.sort(files);
    AiRules rules = new AiRules();
    int games = 0, refused = 0, stuck = 0, differs = 0, failed = 0; long answers = 0; Map<String, Integer> refusedKinds = new TreeMap<>();
    for (Path f : files) {
      String text = new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8);
      for (String pairing : new String[] { "bot-bot", "bot-random", "random-bot" }) for (int i = 0; i < n; i++) {
        long seed = 31L * i + pairing.hashCode();
        Game g; try { g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>()); }
        catch (RuntimeException e) { System.out.println("  CANNOT START " + f.getFileName() + ": " + e); failed++; break; }
        HeuristicBot top = new HeuristicBot(), bottom = new HeuristicBot(); Random rt = new Random(seed * 7 + 1), rb = new Random(seed * 13 + 2);
        int steps = 0, again = 0;
        try {
          while (!rules.over(g) && steps < 30000) {
            Side s = rules.toAct(g); if (s == null) break;
            boolean isBot = pairing.equals("bot-bot") || (pairing.equals("bot-random") ? s == Side.TOP : s == Side.BOTTOM);
            Action act = isBot ? (s == Side.TOP ? top : bottom).choose(g, s == Side.TOP ? rt : rb) : rules.random(g, s == Side.TOP ? rt : rb);
            if (isBot) answers++;
            try { rules.apply(g, act); steps++; again = 0; }
            catch (RuntimeException e) {
              if (isBot) { refused++; refusedKinds.merge(rules.decisionKind(g), 1, Integer::sum); if (refused <= 10) System.out.println("  REFUSED " + f.getFileName() + " " + pairing + " seed " + seed + ": " + act + " at " + g.decision() + " (" + e.getMessage() + ")"); }
              if (++again > 200) break;
            }
          }
        } catch (RuntimeException e) { failed++; System.out.println("  FAILED " + f.getFileName() + " " + pairing + " seed " + seed + ": " + e); continue; }
        games++;
        if (!rules.over(g)) { stuck++; System.out.println("  STUCK " + f.getFileName() + " " + pairing + " seed " + seed); continue; }
        if (!rules.replaysIdentically(g)) { differs++; System.out.println("  REPLAY DIFFERS " + f.getFileName() + " " + pairing + " seed " + seed); }
      }
    }
    System.out.printf("BotRulesSoak: %d scenarios, %d games, %d bot answers: refused %d %s, stuck %d, failed %d, replay differences %d%n",
      files.size(), games, answers, refused, refusedKinds, stuck, failed, differs);
    boolean ok = refused == 0 && stuck == 0 && failed == 0 && differs == 0;
    System.out.println(ok ? "ALL OK" : "FAILED");
    if (!ok) System.exit(1);
  }
}
