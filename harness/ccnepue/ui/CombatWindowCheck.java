// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.GameError;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/** The combat window: shown after a roll, moved by a drag, closed by a click until the next roll. */
public final class CombatWindowCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("001")), new Random(7));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p); g.start(); p.refresh();
      RandomPlayer rp = new RandomPlayer(new Random(3));
      while (g.rolls.isEmpty() || g.decision().kind == Decision.Kind.PLAY_CARD) { try { g.apply(rp.choose(g)); } catch (GameError e) { } }
      p.refresh();
      BoardCanvas b = p.board(); b.layoutView();
      paint(b);
      check(b.cwBounds != null, "window shown after a roll");
      java.awt.geom.Rectangle2D r0 = b.cwBounds;
      Point start = screen(b, r0.getCenterX(), r0.getCenterY());
      send(b, MouseEvent.MOUSE_PRESSED, start); send(b, MouseEvent.MOUSE_DRAGGED, new Point(start.x - 120, start.y + 60)); send(b, MouseEvent.MOUSE_RELEASED, new Point(start.x - 120, start.y + 60));
      paint(b);
      check(b.cwBounds != null && Math.abs(b.cwBounds.getX() - r0.getX() + 120 / b.scale) < 2, "dragged: " + r0 + " -> " + b.cwBounds);
      Point c = screen(b, b.cwBounds.getCenterX(), b.cwBounds.getCenterY());
      send(b, MouseEvent.MOUSE_PRESSED, c); send(b, MouseEvent.MOUSE_RELEASED, c);
      paint(b);
      check(b.cwBounds == null, "closed by a click");
      int n = g.rolls.size();
      while (g.rolls.size() == n && g.phase() != Game.Phase.OVER) { try { g.apply(rp.choose(g)); } catch (GameError e) { } }
      p.refresh(); paint(b);
      check(b.cwBounds != null, "shown again for the next roll, where it was put");
      System.out.println("COMBAT WINDOW OK");
    });
    System.exit(0);
  }
  static void paint(BoardCanvas b) { BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); b.paintComponent(g); g.dispose(); }
  static Point screen(BoardCanvas b, double x, double y) { return new Point((int) Math.round(b.ox + x * b.scale), (int) Math.round(b.oy + y * b.scale)); }
  static void send(BoardCanvas b, int id, Point pt) {
    int mods = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
    MouseEvent e = new MouseEvent(b, id, System.currentTimeMillis(), mods, pt.x, pt.y, 1, false, MouseEvent.BUTTON1);
    for (MouseListener l : b.getMouseListeners()) { if (id == MouseEvent.MOUSE_PRESSED) l.mousePressed(e); if (id == MouseEvent.MOUSE_RELEASED) l.mouseReleased(e); }
    if (id == MouseEvent.MOUSE_DRAGGED) for (MouseMotionListener l : b.getMouseMotionListeners()) l.mouseDragged(e);
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
