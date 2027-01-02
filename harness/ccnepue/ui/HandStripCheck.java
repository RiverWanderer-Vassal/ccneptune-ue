// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Rendered check of the hand strip in every layout (core HandStrip, v0.221.0; Mark, 1 Jan 2027: "do make the hand window /
 * panel handling absolutely core for CCUE"): the band and the column at 1024x700, 1440x875 and 2560x1400, and the hand's
 * own window at three sizes, for each scenario given, after a few moves. Fails when the strip's places have problems
 * (a card or the button off the strip, the button over a card), when a card is drawn off the strip, or when the detach
 * button is missing. Pictures to -Dout (optional).
 * xvfb-run java -cp "hsc:/tmp/nbM:$V/*" ccnepue.ui.HandStripCheck engine/src/ccnepue/scenarios/N0*.txt
 */
public final class HandStripCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { t.printStackTrace(); System.out.println("FAILED (crashed)"); System.exit(2); }
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String[] a) throws Exception {
    String out = System.getProperty("out"); if (out != null) new File(out).mkdirs();
    java.util.prefs.Preferences.userRoot().node("ccnepue/handWindow").clear();
    String was = ViewOptions.handLayout();
    try {
      for (String f : a) {
        Scenario sc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), "UTF-8"));
        Random r = new Random(sc.code.hashCode()); Game g = new Game(sc, r); g.start(Collections.emptySet());
        RandomPlayer pl = new RandomPlayer(r);
        for (int i = 0, rej = 0; i < 12 && rej < 200 && g.phase() != Game.Phase.OVER; ) { try { g.apply(pl.choose(g)); i++; } catch (ccue.engine.GameError e) { rej++; } }
        Standalone s = new Standalone(g); JFrame[] fr = new JFrame[1]; GamePanel[] gp = new GamePanel[1];
        edt(() -> { gp[0] = new GamePanel(s); s.panel = gp[0]; gp[0].tourStep = -1; gp[0].tourShown = true;
          fr[0] = new JFrame("test"); fr[0].setContentPane(gp[0]); fr[0].setBounds(0, 0, 1440, 875); fr[0].setVisible(true); gp[0].refresh(); });
        GamePanel p = gp[0];
        for (Dimension size : new Dimension[] { new Dimension(1440, 875), new Dimension(1024, 700), new Dimension(2560, 1400) })
          for (String layout : new String[] { "BAND", "COLUMN" }) {
            edt(() -> { fr[0].setSize(size); p.handCore().dock(layout); p.placed = null; p.placeHands(); p.revalidate(); p.refresh(); });   // docked by the player (the window is the default, core v0.248.0)
            Thread.sleep(500);
            edt(() -> {
              BufferedImage im = new BufferedImage(Math.max(1, p.getWidth()), Math.max(1, p.getHeight()), BufferedImage.TYPE_INT_RGB);
              Graphics2D gr = im.createGraphics(); p.paintAll(gr); gr.dispose();
              String tag = sc.code + " " + layout + " " + size.width + "x" + size.height;
              if (out != null) try { javax.imageio.ImageIO.write(im, "png", new File(out, tag.replace(' ', '-') + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
              strip(tag, p.hand, true);
            });
          }
        // the hand's own window (core HandWin), at three sizes
        edt(() -> { fr[0].setSize(1440, 875); p.detachHand(); });
        Thread.sleep(1200);
        check(sc.code + " the window opened", p.handWin != null && p.handWin.isShowing());
        if (p.handWin != null) for (Dimension size : new Dimension[] { new Dimension(620, 190), new Dimension(450, 700), new Dimension(1400, 520), new Dimension(320, 140) }) {
          edt(() -> p.handWin.setSize(size)); Thread.sleep(400);
          edt(() -> {
            GamePanel.HandBar b = p.hand;
            BufferedImage im = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_RGB);
            Graphics2D gr = im.createGraphics(); b.paintAll(gr); gr.dispose();
            String tag = sc.code + " WINDOW " + size.width + "x" + size.height;
            if (out != null) try { javax.imageio.ImageIO.write(im, "png", new File(out, tag.replace(' ', '-') + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
            strip(tag, b, false);
          });
        }
        edt(() -> { p.handCore().dock("BAND"); p.closeWindows(); fr[0].dispose(); });
      }
    } finally {
      ViewOptions.setHandLayout(was);
      java.util.prefs.Preferences.userRoot().node("ccnepue/handWindow").clear();
    }
  }
  static void strip(String tag, GamePanel.HandBar b, boolean button) {
    if (!b.isShowing()) { check(tag + ": the hand is not on the screen", false); return; }
    check(tag + ": no strip places", b.strip != null); if (b.strip == null) return;
    check(tag + ": " + b.strip.problems(), b.strip.problems().isEmpty());
    if (button) check(tag + ": the detach button is missing or off the strip " + b.strip.kind + " " + b.strip.button + " " + b.getSize(), b.strip.button != null && new Rectangle(0, 0, b.getWidth(), b.getHeight()).contains(b.strip.button));
    else check(tag + ": a button in the window", b.strip.button == null);
    for (Rectangle r : b.rects) check(tag + ": card drawn off the strip " + r, r.x >= 0 && r.getMaxX() <= b.getWidth() + 8 && r.y >= 0 && r.getMaxY() <= b.getHeight());
    check(tag + ": no cards drawn", !b.rects.isEmpty());
  }
}
