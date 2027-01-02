// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The reaction question on screen (core v0.202.2, Mark 31 Dec 2026 "just follow the memoir 44 pattern"): a close combat
 * with both Archers in the attacker's hand, so the defender (who holds none) is still asked; the tick "Only ask when I
 * hold a reaction card" shows on the prompt, and ticking it makes the defender stand at once.
 *   xvfb-run java -cp build/harness:$V/* ccnepue.ui.ReactionTickCheck art out-dir
 */
public final class ReactionTickCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(a.length > 0 ? a[0] : "art");
    String out = a.length > 1 ? a[1] : "/tmp";
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    Game g = ReactionSetup.game();
    Decision d = g.decision();
    final String[] res = { d != null && d.kind == Decision.Kind.RESPOND && d.side == Side.TOP ? "" : "no reaction question (" + (d == null ? "none" : d.kind + " " + d.side) + ")" };
    final Game game = g;
    GamePanel.setOnlyAskHolding(false, false);
    final JFrame[] f = { null }; final GamePanel[] gp = { null }; final JCheckBox[] tick = { null };
    SwingUtilities.invokeAndWait(() -> {
      Standalone c = new Standalone(game);
      gp[0] = new GamePanel(new Controller() {   // this computer plays the defender only (online), so the tick shows
        public Game game() { return c.game(); }
        public boolean canAct(Side s) { return s == Side.TOP; }
        public Side viewSide() { return Side.TOP; }
        public void act(Action x) { c.game().apply(x); gp[0].refresh(); }
        public void requestUndo() { }
        public void requestOverride(Action x) { }
        public void startGame() { }
        public boolean tourWanted() { return false; }
      });
      f[0] = new JFrame("reaction"); f[0].setContentPane(gp[0]); f[0].setSize(1440, 860); f[0].setVisible(true);
      gp[0].refresh();
    });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { tick[0] = find(gp[0]); snap(f[0], out + "/reaction_tick.png"); });
    if (res[0].isEmpty() && tick[0] == null) res[0] = "no tick on the reaction question";
    if (res[0].isEmpty() && !tick[0].getText().equals(I18n.t("ui.reactions.onlyAsk"))) res[0] = "tick says " + tick[0].getText();
    if (res[0].isEmpty()) {
      SwingUtilities.invokeAndWait(() -> { tick[0].doClick(); gp[0].refresh(); });
      Thread.sleep(1500);
      SwingUtilities.invokeAndWait(() -> snap(f[0], out + "/reaction_tick_on.png"));
      Decision e = game.decision();
      if (!GamePanel.onlyAskHolding) res[0] = "ticking did not turn the setting on";
      else if (e != null && e.kind == Decision.Kind.RESPOND && e.side == Side.TOP) res[0] = "ticked, but still asked with no reaction card";
    }
    // one click on Archers in the hand plays it while its button shows (core v0.206.0 "reactions.oneClick")
    final String[] one = { "" };
    final Game g2 = ReactionSetup.game(true);
    GamePanel.setOnlyAskHolding(false, false);
    SwingUtilities.invokeAndWait(() -> {
      gp[0] = new GamePanel(new Controller() {
        public Game game() { return g2; }
        public boolean canAct(Side s) { return s == Side.TOP; }
        public Side viewSide() { return Side.TOP; }
        public void act(Action x) { g2.apply(x); gp[0].refresh(); }
        public void requestUndo() { }
        public void requestOverride(Action x) { }
        public void startGame() { }
        public boolean tourWanted() { return false; }
      });
      f[0].setContentPane(gp[0]); f[0].validate(); gp[0].refresh();
    });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      GamePanel.HandBar h = gp[0].hand; int k = h.cards.indexOf(Card.ARCHERS);
      if (k < 0 || k >= h.rects.size()) { one[0] = "Archers not drawn in the hand"; return; }
      Rectangle r = h.rects.get(k); int before = g2.historySize();
      h.press(new Point(r.x + r.width / 2, r.y + r.height / 2), 1);
      if (g2.historySize() == before || g2.hand(Side.TOP).contains(Card.ARCHERS)) one[0] = "a click on Archers did not play it";
    });
    System.out.println("RESULT reaction card one click: " + (one[0].isEmpty() ? "OK (Archers played from the hand)" : "FAIL " + one[0]));
    System.out.println("RESULT reaction tick: " + (res[0].isEmpty() ? "OK (asked with both Archers in the attacker's hand; the tick shows; ticked, stands at once)" : "FAIL " + res[0]));
    System.exit(0);
  }
  static JCheckBox find(Container c) {
    for (Component x : c.getComponents()) {
      if (x instanceof JCheckBox && ((JCheckBox) x).isShowing() && ((JCheckBox) x).getText().equals(I18n.t("ui.reactions.onlyAsk"))) return (JCheckBox) x;
      if (x instanceof Container) { JCheckBox r = find((Container) x); if (r != null) return r; }
    }
    return null;
  }
  static void snap(JFrame f, String path) {
    BufferedImage im = new BufferedImage(f.getContentPane().getWidth(), f.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); f.getContentPane().paint(g); g.dispose();
    try { javax.imageio.ImageIO.write(im, "png", new java.io.File(path)); } catch (Exception e) { e.printStackTrace(); }
  }
}
