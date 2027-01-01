// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;

/**
 * The battle log in a window of its own (from CCA UE; core v0.225.0, every game). The log's heading carries its name and a
 * ⧉ button: pressed, the log leaves its place at the right for a window (placed and sized as last time); in the window
 * the same button, or closing it, puts it back. Whether it was out is remembered, so the next game opens it the same way.
 * The game supplies the log panel, the place it docks in and what to re-lay when it moves.
 */
public final class LogWindow {
  public interface Host {
    String t(String key, Object... args);
    /** The window's owner. */
    Component owner();
    /** Called after the log has moved (the game re-lays its hand column, etc.). */
    default void moved() {}
  }
  final Host h;
  final JComponent log; final Container dock; final Object where;
  final java.util.prefs.Preferences prefs;
  JDialog win;

  /** @param node the game's preferences node (e.g. "ccaue/logWindow") */
  public LogWindow(Host h, JComponent log, Container dock, Object where, String node) {
    this.h = h; this.log = log; this.dock = dock; this.where = where;
    this.prefs = java.util.prefs.Preferences.userRoot().node(node);
  }
  public boolean out() { return win != null; }
  public JDialog window() { return win; }
  /** Whether the player last had it out (open it so when a game begins). */
  public boolean wasOut() { return prefs.getBoolean("detached", false); }

  /** The heading: the log's name and the ⧉ button. */
  public JComponent header(Color paper, Color ink) {
    JPanel p = new JPanel(new BorderLayout()); p.setBackground(paper); p.setBorder(BorderFactory.createEmptyBorder(1, 6, 1, 2));
    JLabel t = new JLabel(h.t("ui.panel.battleLog")); t.setFont(t.getFont().deriveFont(Font.BOLD, 12f)); t.setForeground(ink);
    JButton b = button(); p.add(t, BorderLayout.CENTER); p.add(b, BorderLayout.EAST);
    return p;
  }
  /** The ⧉ button alone, for a game that has a heading of its own. */
  public JButton button() {
    JButton b = new ReadableButton("⧉"); b.setMargin(new Insets(0, 4, 0, 4)); b.setFocusable(false); b.setFont(b.getFont().deriveFont(13f));
    b.setToolTipText(Tip.wrap(h.t("ui.log.detach")));
    b.addActionListener(e -> { if (win == null) detach(); else dock(); });
    return b;
  }

  public void detach() {
    if (win != null) { win.toFront(); return; }
    Component oc = h.owner();
    Window owner = oc instanceof Window ? (Window) oc : oc == null ? null : SwingUtilities.getWindowAncestor(oc);
    win = new JDialog(owner, h.t("ui.panel.battleLog"), Dialog.ModalityType.MODELESS);
    win.getRootPane().putClientProperty("ccue.keep", true);
    dock.remove(log); dock.revalidate(); dock.repaint();
    win.add(log);
    Point at = oc != null && oc.isShowing() ? oc.getLocationOnScreen() : new Point(80, 80);
    int ow = oc == null ? 800 : oc.getWidth();
    Rectangle r = new Rectangle(prefs.getInt("x", at.x + Math.max(0, ow - 420)), prefs.getInt("y", at.y + 80), prefs.getInt("w", 380), prefs.getInt("h", 520));
    win.setBounds(onScreen(r));
    win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    win.addComponentListener(new ComponentAdapter() {
      void save() { if (win == null) return; Rectangle b = win.getBounds(); prefs.putInt("x", b.x); prefs.putInt("y", b.y); prefs.putInt("w", b.width); prefs.putInt("h", b.height); }
      @Override public void componentMoved(ComponentEvent e) { save(); }
      @Override public void componentResized(ComponentEvent e) { save(); }
    });
    win.addWindowListener(new WindowAdapter() {
      @Override public void windowClosing(WindowEvent e) { prefs.putBoolean("detached", false); }
      @Override public void windowClosed(WindowEvent e) { putBack(); }
    });
    prefs.putBoolean("detached", true);
    win.setVisible(true);
    h.moved();
  }
  /** The rectangle moved (and shrunk if need be) onto a screen: a window saved on a second screen that is gone comes back. */
  public static Rectangle onScreen(Rectangle r) {
    Rectangle best = null;
    try {
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle b = d.getDefaultConfiguration().getBounds();
        if (b.intersects(r)) return fit(r, b);
        if (best == null) best = b;
      }
    } catch (HeadlessException e) { return r; }
    return best == null ? r : fit(r, best);
  }
  static Rectangle fit(Rectangle r, Rectangle b) {
    int w = Math.min(r.width, b.width), hh = Math.min(r.height, b.height);
    int x = Math.max(b.x, Math.min(r.x, b.x + b.width - w)), y = Math.max(b.y, Math.min(r.y, b.y + b.height - hh));
    return new Rectangle(x, y, w, hh);
  }
  /** Back to its place (closing the window does the same). */
  public void dock() { prefs.putBoolean("detached", false); if (win != null) win.dispose(); }
  void putBack() {
    if (win != null) { win.remove(log); win = null; }
    if (log.getParent() != dock) { if (where == null) dock.add(log); else dock.add(log, where); dock.revalidate(); dock.repaint(); }
    h.moved();
  }

  /** The words in English; games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.panel.battleLog", "Battle log");
    m.put("ui.log.detach", "Take the battle log out into a window of its own (move and size it as you like); the same button, or closing the window, puts it back on the right.");
    EN = Collections.unmodifiableMap(m);
  }
}
