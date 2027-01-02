// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccue.engine.GameError;

import ccnepue.engine.*;
import java.util.*;
import javax.swing.*;

/** Solo: after a turn with combat, the battlefield turns only once the animations have finished (plus the pause). */
public final class FlipCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, true); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("001")), new Random(7));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); h[0] = s; h[1] = p;
      g.start(); p.refresh();
    });
    Standalone s = (Standalone) h[0]; GamePanel p = (GamePanel) h[1];
    RandomPlayer rp = new RandomPlayer(new Random(3));
    for (int turn = 0; turn < 12; turn++) {
      boolean[] fought = new boolean[1]; boolean[] before = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        Game g = s.game; Side start = g.active(); int rolls = g.rolls.size();
        while (g.active() == start && g.phase() != Game.Phase.OVER) { try { g.apply(rp.choose(g)); } catch (GameError e) { } }
        fought[0] = g.rolls.size() > rolls;
        p.refresh(); before[0] = p.board().flipped;
      });
      long t0 = System.currentTimeMillis(); boolean busySeen = false; long busyEnd = -1, flipAt = -1;
      while (System.currentTimeMillis() - t0 < 8000) {
        boolean[] st = new boolean[2];
        SwingUtilities.invokeAndWait(() -> { st[0] = p.board().busy(); st[1] = p.board().flipped; });
        long t = System.currentTimeMillis() - t0;
        if (st[0]) { busySeen = true; busyEnd = -1; } else if (busyEnd < 0) busyEnd = t;
        if (st[1] != before[0]) { flipAt = t; if (st[0]) System.out.println("FAIL turned while animating"); break; }
        Thread.sleep(20);
      }
      System.out.println("turn " + turn + ": combat " + fought[0] + ", animating " + busySeen + ", animations ended " + busyEnd + " ms, board turned at " + flipAt + " ms");
    }
    System.exit(0);
  }
}
