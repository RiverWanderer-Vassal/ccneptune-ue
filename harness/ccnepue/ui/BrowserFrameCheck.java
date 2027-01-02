// SPDX-License-Identifier: LGPL-2.1-or-later
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's frame (core BrowserFrame, v0.256.0): the real browser at the benchmark size, 1440 x 875, with every
 * way in shown (Join a game…, Open a file…, New scenario…), in each play mode: core's BrowserFrame.faults must find nothing
 * (left column, middle, set-up column on the right, Start at its foot), and no row of the set-up column may be cut.
 * With -Dpics=dir it also saves dir/browser_N01.png.
 *   xvfb-run -a java -Dccnepue.art=art -cp "build/mod:$V/*" ccnepue.ui.BrowserFrameCheck
 */
public final class BrowserFrameCheck {
  static int bad, ok;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    ScenarioBrowser.onJoin = () -> { }; ScenarioBrowser.onOpen = () -> { }; ScenarioBrowser.onNewScenario = c -> { };
    String pics = System.getProperty("pics");
    final ScenarioBrowser[] hold = new ScenarioBrowser[1]; final JFrame[] frame = new JFrame[1];
    for (ccue.ui.PlayModes.Mode m : ccue.ui.PlayModes.Mode.values()) {
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(b); f.setSize(1440, 875); f.setVisible(true);
        for (Scenario s : b.all) if (s.code.equals("N01")) b.select(s);
        if (b.modes != null) b.setMode(m);
        lay(b); f.validate();
        hold[0] = b; frame[0] = f;
      });
      Thread.sleep(400);   // the set-up column lays itself out again at its new width (BrowserFrame.Column)
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = hold[0];
        lay(b);
        List<String> f = ccue.ui.BrowserFrame.faults(b, b.start);
        for (String x : f) { System.out.println("FAULT " + m + ": " + x); bad++; }
        // no row of the set-up column cut: every visible row as tall as it asks
        for (JComponent r : new JComponent[] { b.sidesRow, b.whereRow, b.optsRow }) {
          if (r == null || !r.isShowing()) continue;
          if (r.getHeight() < r.getPreferredSize().height) { System.out.println("FAULT " + m + ": a row is cut (" + r.getHeight() + " of " + r.getPreferredSize().height + " px)"); bad++; }
        }
        if (f.isEmpty()) ok++;
        if (pics != null && m == ccue.ui.PlayModes.Mode.values()[0]) try {
          new File(pics).mkdirs();
          BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
          Graphics2D g = im.createGraphics(); b.printAll(g); g.dispose();
          javax.imageio.ImageIO.write(im, "png", new File(pics, "browser_N01.png"));
        } catch (Exception e) { throw new RuntimeException(e); }
        frame[0].dispose();
      });
    }
    System.out.println("RESULT browser frame: " + ok + " modes OK, " + bad + " faults" + (bad == 0 ? ": ALL OK" : ""));
    System.exit(bad == 0 ? 0 : 1);
  }
  static void lay(Component c) { c.doLayout(); if (c instanceof Container) for (Component k : ((Container) c).getComponents()) lay(k); c.validate(); }
}
