// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Every scenario through the interface: the browser preview of each one (ready or not), and for each ready scenario a
 * random game whose screen is redrawn after every step (any exception while drawing fails it). Also lists art the
 * scenarios name that the art folder lacks.
 *   java -Djava.awt.headless=true -Dccnepue.art=art -cp build/mod:build/harness ccnepue.ui.UiSoak [steps] [code…]
 */
public final class UiSoak {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    if (Boolean.getBoolean("figures")) ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, true);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    int steps = a.length > 0 ? Integer.parseInt(a[0]) : 150;
    Set<String> only = new HashSet<>(Arrays.asList(a).subList(Math.min(1, a.length), a.length));
    int[] res = new int[4]; Set<String> missing = new TreeSet<>();
    SwingUtilities.invokeAndWait(() -> {
      for (Map.Entry<String, String> e : Scenarios.all().entrySet()) {
        if (!only.isEmpty() && !only.contains(e.getKey())) continue;
        Scenario sc = Scenario.parse(e.getValue());
        for (Scenario.UnitDef u : sc.units) if (Art.get(u.art + ".png") == null) missing.add(e.getKey() + ":" + u.art);
        for (Scenario.LeaderDef l : sc.leaders) if (Art.get(l.art + ".png") == null) missing.add(e.getKey() + ":" + l.art);
        for (String[] t : sc.riverTiles.values()) if (Art.get(t[0] + ".png") == null) missing.add(e.getKey() + ":" + t[0]);
        for (String[] t : sc.tiles.values()) if (Art.get(t[0] + ".png") == null && Art.get(t[0].replace('_', ' ') + ".png") == null) missing.add(e.getKey() + ":" + t[0]);
        try { BoardCanvas.preview(new Game(sc), 400); } catch (RuntimeException ex) { System.out.println("PREVIEW FAIL " + e.getKey() + ": " + ex); res[2]++; }
        if (!sc.ready()) continue;
        res[0]++;
        Game g = new Game(sc, new Random(e.getKey().hashCode()));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.setSize(1440, 810); Standalone.layout(s.panel);
        BufferedImage im = new BufferedImage(1440, 810, BufferedImage.TYPE_INT_RGB);
        RandomPlayer rp = new RandomPlayer(new Random(e.getKey().hashCode() + 1));
        try {
          g.start(Standalone.startOptions()); s.panel.refresh();
          for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) {
            Decision d = g.decision();
            if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
            if (i % 5 == 0) { Graphics2D gr = im.createGraphics(); s.panel.printAll(gr); gr.dispose(); }
            s.panel.board.selected = null;
            g.apply(rp.choose(g)); s.panel.refresh();
          }
          Graphics2D gr = im.createGraphics(); s.panel.printAll(gr); gr.dispose();
          res[1]++;
        } catch (RuntimeException ex) { System.out.println("UI FAIL " + e.getKey() + " at history " + g.historySize() + ": " + ex); ex.printStackTrace(System.out); res[3]++; }
      }
    });
    System.out.println("ready scenarios " + res[0] + ", played through the UI " + res[1] + ", UI failures " + res[3] + ", preview failures " + res[2]);
    System.out.println("missing art: " + (missing.isEmpty() ? "none" : missing));
    System.exit(res[2] + res[3] == 0 ? 0 : 1);
  }
}
