// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.GameError;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/** A screenshot of the game panel for a scenario after some random play: java ccnepue.ui.Shot code steps out.png [figures] */
public final class Shot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    if (a.length > 3 && a[3].equals("figures")) ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, true);
    SwingUtilities.invokeAndWait(() -> {
      try {
        Game g = new Game(Scenario.parse(Scenarios.text(a[0])), new Random(5));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.setSize(1440, 810); Standalone.layout(p); { String op = System.getProperty("opts", ""); g.start(op.isEmpty() ? Collections.<String>emptySet() : new TreeSet<>(Arrays.asList(op.split(",")))); }
        RandomPlayer rp = new RandomPlayer(new Random(5));
        for (int i = 0; i < Integer.parseInt(a[1]) && g.phase() != Game.Phase.OVER; i++) { try { g.apply(rp.choose(g)); } catch (GameError e) { } }
        p.refresh(); Standalone.layout(p); p.doLayout(); p.validate();
        BufferedImage im = new BufferedImage(1440, 810, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        javax.imageio.ImageIO.write(im, "png", new File(a[2]));
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.exit(0);
  }
}
