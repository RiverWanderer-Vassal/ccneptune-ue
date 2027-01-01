// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.text.MessageFormat;
import javax.swing.*;

/**
 * Taking the hand out into a window of its own and putting it back, the same in every game (Mark, 31 Dec 2026, on
 * Ancients' hand strip: "where is the detach hand button ??? also while we are here, re-docking should occur by
 * shift-drag of the hand window to the docking zone"). Three parts:
 * <ul>
 * <li><b>The detach button</b> on the hand's strip itself, at its top left before the cards ({@link #place}, drawn by
 * {@link #paintButton}: two overlapping windows on a dark square with a gold edge, as Napoleonics' band has had since
 * 16 Nov 2026), with its tooltip ({@link #tip}). Pressed while the window is open, it brings the window back, also when
 * minimised ({@link OwnWindow#front}).</li>
 * <li><b>The window</b> ({@link #window}): a window with its normal title bar and buttons, minimisable ({@link OwnWindow});
 * closing it puts the hand back.</li>
 * <li><b>Docking with Shift</b> ({@link Docker}): the hand window docks only when it is dragged to a docking zone
 * <em>with Shift held</em> and comes to rest there; a plain drag near an edge never docks and lights nothing. Shift is
 * read from every key and mouse event the module sees ({@link #shiftDown}), so Shift pressed before the drag counts
 * while the system's title bar is dragged; and Shift-dragging anywhere inside the window moves it too
 * ({@link Docker#dragByContent}), where Java sees every event, so the gesture works on every system. The zone is lit
 * with "Shift-release to dock: &lt;layout&gt;" ({@link #dockText}).</li>
 * </ul>
 */
public final class HandDock {
  private HandDock() { }

  /** Core's keys and their English. */
  public static final String KEY_TIP = "ui.hand.detachTip",
      EN_TIP = "Put your hand in a window of its own. To put it back, close the window, or hold Shift and drag the window to an edge of the battlefield.";
  public static final String KEY_DOCK = "ui.hand.dockShift", EN_DOCK = "Let go with Shift held to dock: {0}";
  public static final String KEY_WIN_TIP = "ui.hand.windowTip",
      EN_WIN_TIP = "Hold Shift and drag this window to an edge of the battlefield to put the hand back there, or close it.";

  /** The button's side in pixels on a strip, and its gap from the strip's top left corner. */
  public static final int SIZE = 22, INSET = 6;

  static String t(Strings game, String key, String en, Object... args) {
    String v = null;
    if (game != null) try { v = game.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    return MessageFormat.format(en, args);
  }
  /** The detach button's tooltip, in the game's words. */
  public static String tip(Strings game) { return t(game, KEY_TIP, EN_TIP); }
  /** The lit zone's words for a layout's name, in the game's words. */
  public static String dockText(Strings game, String layoutName) { return t(game, KEY_DOCK, EN_DOCK, layoutName); }
  /** The hand window's own tooltip (on its cards' empty space), in the game's words. */
  public static String windowTip(Strings game) { return t(game, KEY_WIN_TIP, EN_WIN_TIP); }

  /** Where the button goes on a strip: its top left corner, before the cards. */
  public static Rectangle place() { return new Rectangle(INSET, HandStrip.Y0, SIZE, SIZE); }   // as HandStrip puts it on a band

  /** The button: two overlapping windows on a dark square with a gold edge, centred whatever its size. */
  public static void paintButton(Graphics2D g0, Rectangle r) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    int bs = Math.min(r.width, r.height);
    g.setColor(new Color(0, 0, 0, 110)); g.fillRoundRect(r.x, r.y, bs, bs, 5, 5);
    g.setColor(new Color(240, 200, 60, 200)); g.setStroke(new BasicStroke(1.2f)); g.drawRoundRect(r.x, r.y, bs - 1, bs - 1, 5, 5);
    g.setColor(new Color(255, 255, 255, 190)); g.setStroke(new BasicStroke(1.3f));
    int o = (bs - 10) / 2;
    g.drawRect(r.x + o + 2, r.y + o, bs - 2 * o - 4, bs - 2 * o - 3);
    g.drawRect(r.x + o, r.y + o + 3, bs - 2 * o - 4, bs - 2 * o - 3);
    g.dispose();
  }

  /** The hand's window: normal title bar and buttons, minimisable (a dialog on the Mac, a frame elsewhere). */
  public static Window window(Window owner, String title) { return OwnWindow.make(owner, title); }

  // ---- Shift, as the module last saw it ----
  private static volatile boolean shift;
  private static boolean listening;
  /** Starts following Shift (idempotent; no effect without a display). */
  public static synchronized void listen() {
    if (listening || GraphicsEnvironment.isHeadless()) return;
    listening = true;
    Toolkit.getDefaultToolkit().addAWTEventListener(HandDock::seen, AWTEvent.KEY_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
  }
  static void seen(AWTEvent e) {
    if (e instanceof KeyEvent && ((KeyEvent) e).getKeyCode() == KeyEvent.VK_SHIFT) {
      if (e.getID() == KeyEvent.KEY_PRESSED) shift = true; else if (e.getID() == KeyEvent.KEY_RELEASED) shift = false;
    } else if (e instanceof InputEvent) shift = ((InputEvent) e).isShiftDown();
  }
  /** Whether Shift is held, as far as the module has seen. */
  public static boolean shiftDown() {
    // the key itself where the system can be asked (macOS, Windows; UnitDetails.KeyState, v0.219.0): Shift pressed or let go
    // in the middle of a title-bar drag, which sends the module no event, still counts
    if (!forTest && UnitDetails.KeyState.available()) { Boolean k = UnitDetails.KeyState.down(); if (k != null) return k; }
    return shift;
  }
  private static volatile boolean forTest;
  /** For tests. */
  static void setShift(boolean on) { forTest = true; shift = on; }

  /** The game's side of docking. */
  public interface Host {
    /** The game's area on the screen (its main panel), or null when it isn't showing. */
    Rectangle gameOnScreen();
    /** The layout the window would dock to where it is now ("BAND", "COLUMN", "ROW"...), or null; by default the
     *  top, left and bottom edges ({@link #edge}). */
    default String modeAt(Rectangle win, Rectangle game) { return edge(win, game); }
    /** Light the zone (game coordinates) where it would dock, or clear it (mode null). */
    void hint(String mode, Rectangle zone);
    /** Dock the hand in this layout and close the window. */
    void dock(String mode);
  }
  /** How near an edge the window must be, in pixels. */
  public static final int NEAR = 14;
  /** The top, left or bottom edge the window lies against: "BAND", "COLUMN", "ROW", or null. */
  public static String edge(Rectangle w, Rectangle me) {
    if (w == null || me == null) return null;
    if (Math.abs(w.y - me.y) < NEAR) return "BAND";
    if (Math.abs(w.x - me.x) < NEAR) return "COLUMN";
    if (Math.abs(w.y + w.height - (me.y + me.height)) < NEAR) return "ROW";
    return null;
  }
  /** The zone lit for a layout, in the game's coordinates. */
  public static Rectangle zone(String mode, Dimension me) {
    if (mode == null) return null;
    switch (mode) {
      case "BAND": return new Rectangle(0, 0, me.width, 130);
      case "COLUMN": return new Rectangle(0, 0, 110, me.height);
      case "ROW": return new Rectangle(0, me.height - 140, me.width, 140);
      default: return null;
    }
  }

  /**
   * Follows a hand window's moves and docks it when it comes to rest in a zone with Shift held. Only moves the player
   * made count (a window "moves" in place when its title or contents change, Napoleonics, 16 Nov 2026), and none in the
   * first moment after it opens.
   */
  public static final class Docker {
    /** How long the window must rest with Shift held before it docks. */
    public static final int REST_MS = 450;
    final Window win; final Host host;
    final long opened = System.currentTimeMillis();
    Point last; String mode;
    final Timer rest;
    final ComponentAdapter moves = new ComponentAdapter() { @Override public void componentMoved(ComponentEvent e) { moved(); } };

    public Docker(Window win, Host host) {
      this.win = win; this.host = host;
      listen();
      last = win.getLocation();
      rest = new Timer(REST_MS, e -> settle()); rest.setRepeats(false);
      win.addComponentListener(moves);
      win.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { stop(); } });
    }
    /** Stops following (the window closed). */
    public void stop() { rest.stop(); if (mode != null) { mode = null; host.hint(null, null); } win.removeComponentListener(moves); }

    void moved() {
      Point now = win.getLocation();
      if (now.equals(last) || System.currentTimeMillis() - opened < 800) { last = now; return; }
      last = now;
      check();
      rest.restart();
    }
    /** Lights or clears the zone for where the window is now: only with Shift held. */
    void check() {
      Rectangle g = host.gameOnScreen();
      String m = shiftDown() && g != null ? host.modeAt(win.getBounds(), g) : null;
      if (!java.util.Objects.equals(m, mode)) { mode = m; host.hint(m, m == null ? null : zone(m, g.getSize())); }
    }
    /** At rest: docks if Shift is (still) held in a zone. */
    void settle() {
      check();
      if (mode == null) return;
      String m = mode; mode = null; host.hint(null, null);
      host.dock(m);
    }

    /** Shift-drag anywhere inside the window moves it (the system's title bar may hide Shift from Java). */
    public Docker dragByContent() {
      Toolkit.getDefaultToolkit().addAWTEventListener(drag, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
      win.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { Toolkit.getDefaultToolkit().removeAWTEventListener(drag); } });
      return this;
    }
    Point grab;
    final AWTEventListener drag = this::dragEvent;
    void dragEvent(AWTEvent ev) {
      if (!(ev instanceof MouseEvent)) return;
      MouseEvent e = (MouseEvent) ev;
      Component src = e.getComponent();
      if (src == null || SwingUtilities.getWindowAncestor(src) != win && src != win) return;
      if (e.getID() == MouseEvent.MOUSE_PRESSED && e.isShiftDown() && SwingUtilities.isLeftMouseButton(e)) { grab = e.getLocationOnScreen(); e.consume(); }
      else if (e.getID() == MouseEvent.MOUSE_DRAGGED && grab != null) {
        Point p = e.getLocationOnScreen(); win.setLocation(win.getX() + p.x - grab.x, win.getY() + p.y - grab.y); grab = p; e.consume();
      } else if (e.getID() == MouseEvent.MOUSE_RELEASED && grab != null) { grab = null; e.consume(); if (e.isShiftDown()) { rest.stop(); settle(); } }
    }
  }
}
