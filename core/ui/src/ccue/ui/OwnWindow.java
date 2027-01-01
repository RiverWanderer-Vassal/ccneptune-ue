// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/**
 * A window of its own beside the game that minimises like the chat window and keeps its place and size (Mark, 31 Dec
 * 2026, of the card manifest: "a window with minimise window feature like chat"). On a Mac, a dialog of the game's window
 * with the yellow minimise button; elsewhere a frame of its own (dialogs there can't be minimised) that stays in front of
 * the game's window, goes away while it is minimised and closes with it, as a dialog would. Its place and size are kept,
 * never while minimised or off every screen. The chat window's own behaviour ({@link ChatPlace}) made general.
 */
public final class OwnWindow {
  private OwnWindow() {}

  /** A new window over {@code owner} (may be null) with this title; not yet shown. */
  public static Window make(Window owner, String title) { return make(owner, title, LosThread.MAC); }

  static Window make(Window owner, String title, boolean mac) {
    if (mac) {
      JDialog d = new JDialog(owner, title);
      d.setModalityType(Dialog.ModalityType.MODELESS);
      d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      d.getRootPane().putClientProperty("Window.minimizable", Boolean.TRUE);
      watch(d);
      return d;
    }
    JFrame f = new JFrame(title);
    f.getRootPane().putClientProperty(OWNER, owner);   // the game's window in all but name: its keys work here (KeyRouter.ownedBy)
    if (owner != null) f.setIconImages(owner.getIconImages());
    f.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    if (owner != null) follow(owner, f);
    return f;
  }

  /** The frame w in front of owner, away while owner is minimised, gone with it: what a dialog of owner's does by itself. */
  static void follow(Window owner, Window w) {
    WindowAdapter a = new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) {
        if (!w.isShowing()) return;
        w.setAutoRequestFocus(false);   // in front, the keys staying with the main window
        try { w.toFront(); } finally { w.setAutoRequestFocus(true); }
      }
      @Override public void windowIconified(WindowEvent e) { if (w.isDisplayable()) w.setVisible(false); }
      @Override public void windowDeiconified(WindowEvent e) {
        if (!w.isDisplayable() || w.isShowing()) return;
        w.setAutoRequestFocus(false);
        if (w instanceof Frame) ((Frame) w).setExtendedState(Frame.NORMAL);
        try { w.setVisible(true); } finally { w.setAutoRequestFocus(true); }
      }
      @Override public void windowClosed(WindowEvent e) { w.dispose(); }
    };
    owner.addWindowListener(a);
    w.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { owner.removeWindowListener(a); } });
  }

  /**
   * Puts w where it was last time (the java.util.prefs node {@code prefsNode}, keys x y w h), or at {@code first}, moved
   * back on screen if the screens changed; then keeps its place and size as it moves.
   */
  public static void keepPlace(Window w, String prefsNode, Rectangle first) {
    java.util.prefs.Preferences p = java.util.prefs.Preferences.userRoot().node(prefsNode);
    Rectangle b = new Rectangle(p.getInt("x", first.x), p.getInt("y", first.y), Math.max(200, p.getInt("w", first.width)), Math.max(140, p.getInt("h", first.height)));
    if (!ChatPlace.onScreen(b)) b.setLocation(first.x, first.y);
    w.setBounds(b);
    w.addComponentListener(new ComponentAdapter() {
      void save() {
        if (!w.isShowing() || w instanceof Frame && ((Frame) w).getExtendedState() != Frame.NORMAL) return;
        Rectangle r = w.getBounds();
        if (r.x <= -30000 || r.y <= -30000) return;   // where Windows puts a minimised window
        p.putInt("x", r.x); p.putInt("y", r.y); p.putInt("w", r.width); p.putInt("h", r.height);
      }
      @Override public void componentMoved(ComponentEvent e) { save(); }
      @Override public void componentResized(ComponentEvent e) { save(); }
    });
  }

  /** The game window a frame of its own stands for (elsewhere than the Mac a frame has no owner). */
  public static final String OWNER = "ccue.ownWindow.owner";
  /** The window w belongs to: its owner, or for a frame of its own the game window it was made for. */
  public static Window ownerOf(Window w) {
    if (w == null) return null;
    if (w.getOwner() != null) return w.getOwner();
    Object o = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane().getClientProperty(OWNER) : null;
    return o instanceof Window ? (Window) o : null;
  }
  private static final String MINIMISED = "ccue.ownWindow.minimised";
  /** Notes when a dialog is minimised with the Mac's yellow button: Java has no state for that on a dialog, and a
   *  minimised dialog still counts as showing. */
  public static void watch(JDialog d) {
    d.addWindowListener(new Watch());
  }
  static final class Watch extends WindowAdapter {
    static void mark(WindowEvent e, Object v) { Window w = e.getWindow(); if (w instanceof RootPaneContainer) ((RootPaneContainer) w).getRootPane().putClientProperty(MINIMISED, v); }
    @Override public void windowIconified(WindowEvent e) { mark(e, Boolean.TRUE); }
    @Override public void windowDeiconified(WindowEvent e) { mark(e, null); }
  }
  /** Whether w is minimised (a frame's state, or a Mac dialog put away with its yellow button) or hidden. */
  public static boolean minimised(Window w) {
    if (w == null || !w.isDisplayable()) return false;
    if (!w.isShowing()) return true;
    if (w instanceof Frame) return (((Frame) w).getExtendedState() & Frame.ICONIFIED) != 0;
    return w instanceof RootPaneContainer && Boolean.TRUE.equals(((RootPaneContainer) w).getRootPane().getClientProperty(MINIMISED));
  }

  /**
   * Brings w back: shown, not minimised, in front (Mark, 31 Dec 2026: "Card manifest button should bring back the window
   * if it is minimised"). A frame is simply restored. Java cannot restore a dialog the Mac has minimised, so that one is
   * swapped for a new dialog in the same place holding the same contents, listeners and name, and the old one is put
   * away without telling its listeners it closed. Returns the window now showing: w, or the dialog that took its place.
   */
  public static Window front(Window w) {
    if (w == null) return null;
    if (w instanceof JDialog && minimised(w) && w.isShowing()) w = swap((JDialog) w);
    if (w instanceof Frame) { Frame f = (Frame) w; if ((f.getExtendedState() & Frame.ICONIFIED) != 0) f.setExtendedState(f.getExtendedState() & ~Frame.ICONIFIED); }
    if (!w.isShowing()) w.setVisible(true);
    w.toFront();
    return w;
  }
  static JDialog swap(JDialog old) {
    JDialog d = new JDialog(old.getOwner(), old.getTitle());
    d.setModalityType(Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(old.getDefaultCloseOperation());
    d.setName(old.getName());
    d.getRootPane().putClientProperty("Window.minimizable", old.getRootPane().getClientProperty("Window.minimizable"));
    Rectangle b = old.getBounds();
    java.awt.event.WindowListener[] wl = old.getWindowListeners();
    java.awt.event.ComponentListener[] cl = old.getComponentListeners();
    for (java.awt.event.WindowListener l : wl) old.removeWindowListener(l);
    for (java.awt.event.ComponentListener l : cl) old.removeComponentListener(l);
    Container cp = old.getContentPane();
    old.setContentPane(new JPanel());
    old.dispose();
    d.setContentPane(cp);
    for (java.awt.event.WindowListener l : wl) d.addWindowListener(l);   // the Watch comes across too (it marks whichever window it hears)
    for (java.awt.event.ComponentListener l : cl) d.addComponentListener(l);
    d.setBounds(b);
    return d;
  }
}
