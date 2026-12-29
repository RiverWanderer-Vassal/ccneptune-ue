package ccue.ui;

import java.awt.*;
import java.util.Collections;
import java.util.List;
import javax.swing.*;

/**
 * The dice tray in a window of its own (core standard; Mark, CCN issue 93: "a separate window that displays the
 * current/last dice roll, as it would be displayed on the map"), as v4's Dice Tray window. Opened and shut by the dice
 * button among the battlefield's buttons. It shows the last roll, or each roll of the last step that rolled several
 * times, drawn as the battlefield's tray draws them, settled; it keeps them after the battlefield's tray has faded or
 * been closed, until the next roll. Never takes the keys from the game; remembers where it was put.
 *
 * From CCN UE ({@code ccnue.ui.DiceTrayWindow}) in core v0.125.0. The game draws each roll's box through {@link Host}.
 *
 * @param <R> the game's roll type
 */
public final class DiceTrayWindow<R> {
  /** What the game supplies. */
  public interface Host<R> {
    /** A component in the game's window (owns the tray), or null when no game is open. */
    Component owner();
    /** The battlefield (the tray first opens at its top right; repainted so its button shows open or shut). */
    Component board();
    /** The game's rolls, oldest first (the same list object while the game is the same). */
    List<R> rolls();
    /** The first roll of the last step's chain, or -1 for just the newest. */
    default int chainFrom() { return -1; }
    /** The dice slots a roll's box needs (sizes the window). */
    int slots(R r);
    /** The height of r's box at width w with dice of size dw. */
    double boxH(R r, double w, int dw);
    /** Draws r's box at (x, y), w x h, dice of size dw, settled. */
    void paintRoll(Graphics2D g, R r, double x, double y, double w, double h, int dw);
    /** "Dice tray" in the player's language. */
    String title();
    /** "No dice rolled yet" in the player's language. */
    String none();
    /** Where its place is kept (the game's own preferences node). */
    java.util.prefs.Preferences prefs();
  }

  private final Host<R> h;
  private JDialog win;
  private final Tray tray = new Tray();
  private int from = -1, to = -1; private Object of;
  public DiceTrayWindow(Host<R> h) { this.h = h; }

  public boolean isOpen() { return win != null && win.isVisible(); }
  public void toggle() { if (isOpen()) close(); else open(); }
  public void close() {
    if (win == null) return;
    Point p = win.getLocation(); h.prefs().putInt("x", p.x); h.prefs().putInt("y", p.y);
    win.setVisible(false); win.dispose(); win = null;
    if (h.board() != null) h.board().repaint();   // the map button shows it shut
  }
  public void open() {
    Component o = h.owner();
    if (o == null || GraphicsEnvironment.isHeadless()) return;
    win = new JDialog(SwingUtilities.getWindowAncestor(o), h.title(), Dialog.ModalityType.MODELESS);
    win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { close(); } });
    win.setFocusableWindowState(false);   // never takes the keys from the game
    win.setContentPane(tray);
    update();
    win.pack();
    int x = h.prefs().getInt("x", Integer.MIN_VALUE), y = h.prefs().getInt("y", Integer.MIN_VALUE);
    Component b = h.board();
    if ((x == Integer.MIN_VALUE || !onAScreen(x, y)) && b != null && b.isShowing()) { Point p = b.getLocationOnScreen(); x = p.x + b.getWidth() - win.getWidth() - 60; y = p.y + 20; }
    if (x != Integer.MIN_VALUE) win.setLocation(x, y);
    win.setVisible(true);
    if (b != null) b.repaint();
  }
  static boolean onAScreen(int x, int y) {
    for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) if (d.getDefaultConfiguration().getBounds().contains(x + 40, y + 10)) return true;
    return false;
  }
  /** After each step: the newest rolls, if there are new ones (or the game changed, or an undo took them back). */
  public void update() {
    if (win == null) return;
    if (h.owner() == null) { close(); return; }
    if (!pick()) return;
    Dimension was = tray.getPreferredSize();
    tray.revalidate();
    if (!tray.getPreferredSize().equals(was)) win.pack();
    tray.repaint();
  }
  /** Chooses the rolls to show; false when they are the ones shown already. */
  boolean pick() {
    List<R> rolls = h.rolls(); int n = rolls == null ? 0 : rolls.size();
    int c = h.chainFrom(), f = c >= 0 && c < n ? c : n - 1;
    if (rolls == of && f == from && n == to) return false;
    of = rolls; from = f; to = n;
    return true;
  }
  /** The rolls shown. */
  public List<R> shown() {
    List<R> rolls = h.rolls();
    if (rolls == null || from < 0 || to > rolls.size() || from >= to) return Collections.emptyList();
    return rolls.subList(from, to);
  }
  /** The tray's content (tests, shots). */
  public JComponent content() { pick(); return tray; }

  /** The rolls, each in the battlefield tray's box, at its own size (one under the other). */
  final class Tray extends JComponent {
    static final int DW = 46, PAD = 8;
    double boxW() { int maxN = 1; for (R r : shown()) maxN = Math.max(maxN, h.slots(r)); return Math.max(380, maxN * (DW + 6) + 40); }
    @Override public Dimension getPreferredSize() {
      List<R> l = shown(); double w = boxW();
      if (l.isEmpty()) return new Dimension((int) w + 2 * PAD, 90);
      double ht = 0; for (R r : l) ht += h.boxH(r, w, DW) + 6;
      return new Dimension((int) Math.ceil(w) + 2 * PAD + 6, (int) Math.ceil(ht) + 2 * PAD);
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setColor(new Color(0x2b2418)); g.fillRect(0, 0, getWidth(), getHeight());
      List<R> l = shown(); double w = boxW(), y = PAD;
      if (l.isEmpty()) {
        g.setColor(new Color(235, 228, 205)); g.setFont(new Font("SansSerif", Font.ITALIC, 13));
        TextFit.draw(g, h.none(), PAD + 6, 48, getWidth() - 2 * PAD - 12, -1);
      }
      try { for (R r : l) { double bh = h.boxH(r, w, DW); h.paintRoll(g, r, PAD, y, w, bh, DW); y += bh + 6; } }
      catch (RuntimeException e) { /* a game changing under the paint: the next update draws it again */ }
      g.dispose();
    }
  }
}
