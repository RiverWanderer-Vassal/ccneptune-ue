// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The screen part of {@link ccnepue.engine.HiddenCardsCheck} (on the cloud test screen): the whole game window for one
 * viewer (a player's seat, or an observer), its texts gathered (labels, buttons, text areas, tooltips, the battle log,
 * the card manifest's list), and any card of another seat the window would show face up.
 */
public final class HiddenCardsScreen {
  static { HiddenCardsCheck.screen = HiddenCardsScreen::texts; }

  static final class Viewer implements Controller {
    final Game g; final Side side;
    Viewer(Game g, Side side) { this.g = g; this.side = side; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(Side s) { return side != null && s == side; }
    @Override public Side viewSide() { return side == null ? Side.BOTTOM : side; }
    @Override public void act(ccnepue.engine.Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(ccnepue.engine.Action a) { }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean isObserver() { return side == null; }
    @Override public boolean tourWanted() { return false; }
  }

  static JFrame frame;
  static String[] texts(Game g, Side viewer) {
    String[][] out = new String[1][];
    try {
      SwingUtilities.invokeAndWait(() -> {
        Viewer v = new Viewer(g, viewer);
        GamePanel p = new GamePanel(v);
        if (frame == null) { frame = new JFrame("hidden cards"); frame.setSize(1400, 900); }
        frame.getContentPane().removeAll(); frame.getContentPane().add(p); frame.setVisible(true); frame.validate();
        p.refresh(); frame.validate();
        StringBuilder b = new StringBuilder();
        Deque<Component> q = new ArrayDeque<>(); q.add(frame.getContentPane());
        while (!q.isEmpty()) {
          Component c = q.poll();
          if (c instanceof JLabel) b.append(((JLabel) c).getText()).append('\n');
          if (c instanceof AbstractButton) b.append(((AbstractButton) c).getText()).append('\n');
          if (c instanceof javax.swing.text.JTextComponent) b.append(((javax.swing.text.JTextComponent) c).getText()).append('\n');
          if (c instanceof JComponent) { String tt = ((JComponent) c).getToolTipText(); if (tt != null) b.append(tt).append('\n'); }
          if (c instanceof Container) q.addAll(Arrays.asList(((Container) c).getComponents()));
        }
        // the card manifest's list for this viewer, as its window would show it
        for (ccue.ui.CardManifest.Deck d : new NepCardManifest(v, p::faceUp).decks()) for (ccue.ui.CardManifest.Row r : d.rows) { b.append(r.name); for (ccue.ui.CardManifest.Place pl : r.places) b.append(' ').append(pl.role).append(pl.n); b.append('\n'); }
        for (String l : g.log()) b.append(l).append('\n');
        // any other seat's card shown face up here
        StringBuilder up = new StringBuilder();
        for (Side s : Side.values()) if (s != viewer) for (Card k : g.hand(s)) if (!k.isHidden() && p.faceUp(s, k)) up.append(s).append(':').append(k).append(' ');
        out[0] = new String[] { b.toString(), up.toString() };
        frame.getContentPane().removeAll();
      });
    } catch (Exception e) { throw new RuntimeException(e); }
    return out[0];
  }
}
