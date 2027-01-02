// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccnepue.engine.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Before the start the side bars show each side's opening Command cards (core OpeningCounts, v0.254.0; Mark, 2 Jan
 * 2027). For every scenario, set out and not started: the count shown is the scenario's Command size for each side, the
 * game itself is untouched (no step, no cards dealt), and once started the count is the game's own.
 *   xvfb-run java -cp build/harness:$V/* ccnepue.ui.OpeningCountsCheck [scenarios dir]
 */
public final class OpeningCountsCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }
  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccnepue/scenarios");
    List<Path> files = new ArrayList<>(); try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "N*.txt")) { for (Path p : ds) files.add(p); }
    Collections.sort(files);
    for (Path f : files) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8));
      Game g = new Game(sc, new Random(1));
      Standalone c = new Standalone(g); GamePanel[] gp = new GamePanel[1];
      SwingUtilities.invokeAndWait(() -> { c.panel = gp[0] = new GamePanel(c); });
      for (Side s : Side.values()) {
        int want = sc.cards.get(s);   // the scenario's Command size
        int shown = gp[0].opening(g).handShown(s);
        check(shown == want && want > 0, f.getFileName() + " " + s + ": before the start the side bar shows " + shown + " Command cards (the scenario's Command size: " + want + ")");
        check(g.handShown(s) == 0, f.getFileName() + " " + s + ": the game itself has no cards dealt before the start");
      }
      check(g.historySize() == 0, f.getFileName() + ": the game is not started by showing its counts");
      g.start();
      for (Side s : Side.values()) check(gp[0].opening(g) == g, f.getFileName() + " " + s + ": once started, the side bar shows the game's own counts");
    }
    check(oks >= 20, "enough checks (" + oks + ")");
    System.out.println(fails == 0 ? "OpeningCountsCheck ALL OK (" + oks + " checks)" : "OpeningCountsCheck FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
