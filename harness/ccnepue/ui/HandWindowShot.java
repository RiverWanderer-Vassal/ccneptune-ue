// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/**
 * The hand in its own window by default (core v0.248.0; Mark, 2 Jan 2027): a real screen with the game window and the hand
 * window, for a Command hand of five and of six (the scenario's first side given that many cards). Checks: no hand window
 * while the battlefield is set out; once the cards are dealt the window opens by itself; the battlefield is the same size
 * before and after (it took the strip's room from the start); the six-card window is one card and a gap wider than the
 * five-card one; a size the player set is kept. Pictures of the whole screen to <out>.
 *   xvfb-run -s "-screen 0 1440x900x24" java -Dccnepue.art=art -cp "hws:/tmp/nbM:$V/*" ccnepue.ui.HandWindowShot engine/src/ccnepue/scenarios/N02.txt <out>
 */
public final class HandWindowShot {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { t.printStackTrace(); System.out.println("FAILED (crashed)"); System.exit(2); }
    System.out.println(fails == 0 ? "HandWindowShot ALL OK (" + checks + ")" : "HandWindowShot FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));   // the cards and pieces from the repo's art folder
    String text = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[0])), "UTF-8"); File out = new File(a[1]); out.mkdirs();
    Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    String tagScr = scr.width + "x" + scr.height;
    Map<Integer, Dimension> win = new TreeMap<>();
    java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userRoot().node("ccnepue/handWindow");
    for (int n : new int[] { 5, 6 }) {
      prefs.clear();
      Scenario sc = Scenario.parse(text.replaceFirst("(side: TOP [^\\n]*?)cards=\\d+", "$1cards=" + n));
      Game g = new Game(sc, new Random(7));
      Standalone s = new Standalone(g); JFrame[] fr = new JFrame[1]; GamePanel[] gp = new GamePanel[1];
      edt(() -> { gp[0] = new GamePanel(s); s.panel = gp[0]; gp[0].tourStep = -1; gp[0].tourShown = true;
        fr[0] = new JFrame("Neptune"); fr[0].setContentPane(gp[0]); fr[0].setBounds(scr); fr[0].setVisible(true); gp[0].refresh(); });
      GamePanel p = gp[0]; Thread.sleep(1200);
      Dimension[] boardBefore = new Dimension[1];
      edt(() -> { boardBefore[0] = p.board().getSize(); });
      check(n + " cards: no hand window while the battlefield is set out", p.handWin == null);
      check(n + " cards: the battlefield laid out for the hand's window from the start", "WINDOW".equals(p.handMode()));
      edt(() -> { g.start(Collections.emptySet()); p.refresh(); });   // hot seat: the battlefield turns for the side to play just after the deal
      for (int i = 0; i < 40 && (p.handWin == null || !p.handWin.isShowing()); i++) Thread.sleep(100);
      Thread.sleep(2500);   // fitted as it pops up, and the battlefield turned
      check(n + " cards: the hand's window opened by itself once the cards were dealt", p.handWin != null && p.handWin.isShowing());
      if (p.handWin == null) { edt(() -> fr[0].dispose()); continue; }
      Dimension[] after = new Dimension[1]; Rectangle[] wb = new Rectangle[1];
      edt(() -> { after[0] = p.board().getSize(); wb[0] = p.handWin.getBounds(); });
      check(n + " cards: the battlefield kept its size as the window opened (" + boardBefore[0].width + "x" + boardBefore[0].height + " -> " + after[0].width + "x" + after[0].height + ")", boardBefore[0].equals(after[0]));
      check(n + " cards: the hand shown is " + n + " cards", g.hand(p.hand.handSide()).size() == n);
      win.put(n, wb[0].getSize());
      { java.util.List<Rectangle> own = new ArrayList<>(); edt(() -> own.addAll(p.board().ownPieces(p.hand.handSide(), p.board().flipped))); int hid = 0; for (Rectangle r : own) if (wb[0].contains(r.x + r.width / 2, r.y + r.height / 2)) hid++;
        check(n + " cards: none of " + own.size() + " own ships under the window (" + hid + ")", hid == 0 && !own.isEmpty()); }
      BufferedImage im = new Robot().createScreenCapture(scr);
      javax.imageio.ImageIO.write(im, "png", new File(out, "neptune-hand-window-" + n + "-cards-" + tagScr + ".png"));
      System.out.println(n + " cards: window " + wb[0] + ", battlefield " + after[0]);
      if (n == 6) {   // a size the player sets is kept
        edt(() -> { p.handWin.setSize(wb[0].width - 90, wb[0].height + 40); }); Thread.sleep(600);
        Dimension[] got = new Dimension[1]; edt(() -> { p.refresh(); got[0] = p.handWin.getSize(); }); Thread.sleep(800); edt(() -> got[0] = p.handWin.getSize());
        check("a size the player set is kept (" + got[0].width + "x" + got[0].height + ")", got[0].width == wb[0].width - 90 && got[0].height == wb[0].height + 40);
      }
      edt(() -> { p.closeWindows(); fr[0].dispose(); });
    }
    if (win.size() == 2) {
      Dimension w5 = win.get(5), w6 = win.get(6);
      Dimension e5 = ccue.ui.HandStrip.windowSize(5, 0, GamePanel.HandBar.CW, GamePanel.HandBar.CH, null), e6 = ccue.ui.HandStrip.windowSize(6, 0, GamePanel.HandBar.CW, GamePanel.HandBar.CH, null);
      int step = e6.width - e5.width;
      check("six cards: one card and a gap wider than five (" + (w6.width - w5.width) + " px, expected " + step + ")", Math.abs((w6.width - w5.width) - step) <= 2);
      check("same height for five and six", w5.height == w6.height);
    }
    // a player who docked before the window became the default (a saved hand.detached=false, no hand.outDefault): the hand
    // opens in its window once (core HandWin.adoptDefault, v0.261.2), and More… › Hand offers "In its own window" first, ticked
    prefs.clear(); prefs.putBoolean("hand.detached", false);
    {
      Game g = new Game(Scenario.parse(text), new Random(7));
      Standalone s = new Standalone(g); JFrame[] fr = new JFrame[1]; GamePanel[] gp = new GamePanel[1];
      edt(() -> { gp[0] = new GamePanel(s); s.panel = gp[0]; gp[0].tourStep = -1; gp[0].tourShown = true;
        fr[0] = new JFrame("Neptune"); fr[0].setContentPane(gp[0]); fr[0].setBounds(scr); fr[0].setVisible(true); gp[0].refresh(); });
      GamePanel p = gp[0]; Thread.sleep(800);
      check("docked before the default: the hand goes to its window", "WINDOW".equals(p.handMode()));
      String[] ch = ccue.ui.HandWin.choices(ViewOptions.HAND_LAYOUTS);
      check("the hand layout choices start with In its own window", ccue.ui.HandWin.WINDOW.equals(ch[0]));
      check("In its own window is the ticked choice", p.handCore().ticked(ch[0], ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT));
      edt(() -> p.handCore().choose("COLUMN", false)); Thread.sleep(300);
      check("a dock chosen now is kept", !"WINDOW".equals(p.handMode()));
      edt(() -> { p.closeWindows(); fr[0].dispose(); });
    }
    prefs.clear();
  }
}
