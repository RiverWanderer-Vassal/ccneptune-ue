package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import javax.swing.*;

/**
 * The pointer (Mark, 17 Nov 2026: "like on BGA ... a free-form indicator that can point to any window"). Alt + click
 * (Option + click on a Mac) anywhere in the module's windows turns your pointer on; it follows your mouse on the other
 * players' screens as a pointing finger with your name, starting with a flash. Holding Alt / Option flashes it (and keeps
 * it flashing while held); Alt / Option + click again turns it off. On the battlefield it follows the board (whatever the
 * other player's zoom, pan or view side); elsewhere it goes to the same place in the same kind of window.
 * Each flash is also written into the game's log (by email: shown when the log is stepped through, a display option, on
 * by default). From CCN UE (Mark, 17 Nov 2026), made game-neutral for core: the module supplies {@link Link} (sending,
 * the log mark, its player's name), {@link Board} (board fractions) and {@link #mainPanel} / {@link #ownPackages}.
 */
public final class Pointer {
  private Pointer() {}

  /** What the module supplies: sending (never logged), the log mark, and this player's name. */
  public interface Link {
    void send(String where, double x, double y, boolean flash, boolean on);
    void mark(String where, double x, double y);
    String me();
  }

  /** The battlefield, as the pointer needs it: fractions of the whole board, whatever the zoom, pan or view side. */
  public interface Board {
    JComponent component();
    /** The fraction of the battlefield under a point on the component, or null. */
    double[] toFraction(Point p);
    /** The point on the component for a fraction of the battlefield, or null. */
    Point fromFraction(double fx, double fy);
  }
  /** The game's main panel class (its window is "the main window" wherever its other parts are). */
  public static Class<?> mainPanel;
  /** The packages whose components name a window's kind (the game's ui and core's). */
  public static String[] ownPackages = { "ccue.ui." };

  /** A client property: set it to {@code Boolean.TRUE} on a component (a hand panel) to keep the pointer off over it
   *  and everything inside it (Mark, 22 Nov 2026: "turn off over a hand panel"). */
  public static final String OFF = "ccue.pointer.off";
  /** Whether the pointer is out of sight because the mouse is over a window or part where it does not go. */
  static boolean away;

  static Link link;
  /** Told when this player turns his pointer on or off (the panel says so). */
  public static java.util.function.Consumer<Boolean> onToggle;
  static boolean on, alt;
  static long lastSend;
  static String where; static double px, py;
  /** The battlefield (board positions go by the board, not the screen). */
  public static Board board;

  public static void install(Link l) {
    if (link != null) { link = l; return; }
    link = l;
    Toolkit.getDefaultToolkit().addAWTEventListener(Pointer::safeEvent, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
  }
  public static boolean isOn() { return on; }

  /** The pointer is a courtesy: whatever goes wrong in it must never reach the player as an error. */
  static void safeEvent(AWTEvent ev) { try { event(ev); } catch (RuntimeException | Error x) { if (x instanceof VirtualMachineError) throw (Error) x; } }
  static void event(AWTEvent ev) {
    if (link == null) return;
    if (ev instanceof MouseEvent) {
      MouseEvent e = (MouseEvent) ev;
      if (!(e.getComponent() instanceof Component)) return;
      boolean altClick = e.getID() == MouseEvent.MOUSE_CLICKED && SwingUtilities.isLeftMouseButton(e) && e.isAltDown() && e.getClickCount() == 1;
      // a plain click anywhere turns it off too (Mark, Issus Epic, 21 Nov 2026: "A single click anywhere should turn pointer off")
      boolean plainOff = on && e.getID() == MouseEvent.MOUSE_CLICKED && !e.isAltDown();
      if (altClick || plainOff) {
        on = !on; alt = false;
        if (onToggle != null) onToggle.accept(on);
        // your own cue: the pointing-hand cursor over the module's windows while it is on (Mark, 17 Nov 2026, Czarnowo
        // [t4.3.110]: "no sign of the pointer" in a test alone; the finger itself shows only on the other players' screens)
        for (Window w : Window.getWindows()) if (w.isShowing() && !View.NAME.equals(w.getName())) w.setCursor(on ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
        away = on && !allowed(e.getComponent(), e.getLocationOnScreen());
        if (away || !locate(e)) { if (!on || away) showOwn(false); if (!on && where != null) link.send(where, px, py, false, false); return; }
        link.send(where, px, py, on, on);   // starting with a flash
        if (on) link.mark(where, px, py);
        showOwn(on);
        return;
      }
      if (on && (e.getID() == MouseEvent.MOUSE_MOVED || e.getID() == MouseEvent.MOUSE_DRAGGED)) {
        // only over the map and the main window, and never over a hand (Mark, 22 Nov 2026: "Player pointer must turnoff
        // when over window that is not the map or main window. And also turn off over a hand panel. It can turn on
        // again automatically once back on a valid window or part of")
        if (!allowed(e.getComponent(), e.getLocationOnScreen())) {
          if (!away) { away = true; if (where != null) link.send(where, px, py, false, false); showOwn(false); }
          return;
        }
        boolean back = away; away = false;
        long now = System.currentTimeMillis();
        if (!back && now - lastSend < 90) return;   // about ten a second
        if (!locate(e)) return;
        lastSend = now;
        link.send(where, px, py, alt || e.isAltDown(), true);
        showOwn(true);
      }
      return;
    }
    if (ev instanceof KeyEvent && on) {
      KeyEvent k = (KeyEvent) ev;
      if (k.getKeyCode() != KeyEvent.VK_ALT) return;
      if (away) return;
      if (k.getID() == KeyEvent.KEY_PRESSED && !alt) { alt = true; if (where != null) { link.send(where, px, py, true, true); link.mark(where, px, py); showOwn(true); } }
      if (k.getID() == KeyEvent.KEY_RELEASED && alt) { alt = false; if (where != null) { link.send(where, px, py, false, true); showOwn(true); } }
    }
  }

  /** May the pointer show at this point? Only in the main window or the battlefield's window, and not over a component
   *  marked {@link #OFF} (or inside one). */
  static boolean allowed(Component c, Point screen) {
    if (c == null || !c.isShowing()) return false;
    Window w = c instanceof Window ? (Window) c : SwingUtilities.getWindowAncestor(c);
    if (w == null) return false;
    JComponent b = board == null ? null : board.component();
    boolean mapWindow = b != null && b.isShowing() && SwingUtilities.getWindowAncestor(b) == w;
    if (!mapWindow && !holds(w, 0)) return false;
    Component deep = c;
    if (screen != null && w.isShowing()) {   // the component under the mouse, in case the event came from a parent
      Point q = new Point(screen); SwingUtilities.convertPointFromScreen(q, w);
      Component d = SwingUtilities.getDeepestComponentAt(w, q.x, q.y);
      if (d != null) deep = d;
    }
    for (Component x = deep; x != null; x = x.getParent())
      if (x instanceof JComponent && Boolean.TRUE.equals(((JComponent) x).getClientProperty(OFF))) return false;
    return true;
  }

  /** Where the mouse is, as the other players' screens can find it: on the board, or in a kind of window. */
  static boolean locate(MouseEvent e) {
    Component c = e.getComponent();
    // (Nick Parry, 17 Nov 2026, 0.1.170: a click on a window being closed at the game's end threw "Destination
    // component not connected to component tree hierarchy": only components still on screen are located)
    if (c == null || !c.isShowing()) return false;
    Point sp = e.getLocationOnScreen();
    JComponent b = board == null ? null : board.component();
    if (b != null && b.isShowing()) {
      Point bp = new Point(sp); SwingUtilities.convertPointFromScreen(bp, b);
      if (bp.x >= 0 && bp.y >= 0 && bp.x < b.getWidth() && bp.y < b.getHeight() && SwingUtilities.getWindowAncestor(c) == SwingUtilities.getWindowAncestor(b)) {
        double[] f = board.toFraction(bp);
        if (f != null) { where = "B"; px = f[0]; py = f[1]; return true; }
      }
    }
    Window w = c instanceof Window ? (Window) c : SwingUtilities.getWindowAncestor(c);
    if (w == null) return false;
    JRootPane rp = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : null;
    Component base = rp != null ? rp : w;
    Point q = new Point(sp); SwingUtilities.convertPointFromScreen(q, base);
    if (base.getWidth() <= 0 || base.getHeight() <= 0) return false;
    where = "W:" + key(w); px = q.x / (double) base.getWidth(); py = q.y / (double) base.getHeight();
    return true;
  }

  /** A window's kind, the same on every player's screen: the module's own panel in it, or the window's class. */
  static String key(Window w) {
    if (holds(w, 0)) return "GamePanel";   // the main window: wherever its other parts are
    String k = firstOwn(w, 0);
    return k != null ? k : w.getClass().getSimpleName();
  }
  static boolean holds(Component c, int depth) {
    if (mainPanel != null && mainPanel.isInstance(c)) return true;
    if (depth > 10 || !(c instanceof Container)) return false;
    for (Component ch : ((Container) c).getComponents()) if (holds(ch, depth + 1)) return true;
    return false;
  }
  static String firstOwn(Component c, int depth) {
    if (c instanceof View) return null;   // a pointer drawn in the window is not what the window is
    if (depth > 0) {
      String n = c.getClass().getName();
      for (String pk : ownPackages) if (n.startsWith(pk)) return c.getClass().getSimpleName();
      if (n.endsWith(".Chatter")) return "Chatter";
    }
    if (depth > 8 || !(c instanceof Container)) return null;
    if (mainPanel != null && mainPanel.isInstance(c)) return "GamePanel";
    for (Component ch : ((Container) c).getComponents()) { String k = firstOwn(ch, depth + 1); if (k != null) return k; }
    return null;
  }

  /** This player's own pointer, drawn here as the others see it (Mark, Issus Epic, 21 Nov 2026: "We need a player to
   *  see their own pointer"): the same finger with "You", where it was last placed. */
  static void showOwn(boolean visible) {
    SwingUtilities.invokeLater(() -> View.show(OWN, where, px, py, alt, visible && on));
  }
  static final String OWN = "\u0000own";
  /** Told when another player's pointer appears, moves to another window or goes: who, and the kind of window it is in
   *  (null when it is gone). The game shows a note ("Mark is pointing at the map") whose click calls {@link #bringForward}. */
  public static java.util.function.BiConsumer<String, String> onPointing;
  /**
   * Each player's own colour (Mark, 21 Nov 2026: "pointer should be in the same colour as the player's colour - text too -
   * but make sure it contrasts well with the board color"): the game gives the colour for a player's name, or null for
   * the standard red. The finger and the name are drawn in it, edged with a dark or light halo ({@link #halo}) so they
   * stand out on any board.
   */
  public static java.util.function.Function<String, Color> colourOf;
  /**
   * The hand comes from the pointing player's own side of the battlefield (Mark, 30 Nov 2026, CCN Epic Friedland: "is the
   * hand pointer in CCN STILL not orientation aware???"): the game says whether that player's side sits at the top of
   * this screen's view (null, or false: at the bottom); the hand then reaches down from above, else up from below.
   */
  public static java.util.function.Predicate<String> fromTop;
  /** The hand's size (Mark, 30 Nov 2026: "hand about 60% of current size"). */
  public static final double SCALE = 0.6;
  /** The halo for text or a mark drawn in colour c: near-black for a light colour, near-white for a dark one. */
  public static Color halo(Color c) { return luminance(c) > 0.45 ? new Color(20, 20, 20, 230) : new Color(255, 255, 255, 235); }
  /** Relative luminance (WCAG), 0 black to 1 white. */
  public static double luminance(Color c) {
    double[] v = { c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0 };
    for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
    return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
  }
  /** The player's colour, or null for the standard look. */
  static Color colour(String who) {
    if (colourOf == null || who == null || who.isEmpty()) return null;
    try { return colourOf.apply(who); } catch (RuntimeException e) { return null; }
  }
  /** Brings the window another player is pointing into to the front (never closes a window: Mark, 21 Nov 2026). */
  public static void bringForward(String who) {
    java.util.Map<Window, View> m = View.views.get(who == null ? "" : who); if (m == null) return;
    for (java.util.Map.Entry<Window, View> e : m.entrySet()) if (e.getValue().isVisible() && e.getKey().isShowing()) {
      Window w = e.getKey();
      if (w instanceof Frame && (((Frame) w).getExtendedState() & Frame.ICONIFIED) != 0) ((Frame) w).setExtendedState(((Frame) w).getExtendedState() & ~Frame.ICONIFIED);
      w.toFront(); return;
    }
  }
  /** The players whose pointers are showing here, with the kind of window each is in. */
  public static java.util.Map<String, String> pointing() {
    java.util.Map<String, String> r = new java.util.TreeMap<>();
    for (java.util.Map.Entry<String, java.util.Map<Window, View>> e : View.views.entrySet()) {
      if (OWN.equals(e.getKey())) continue;
      for (java.util.Map.Entry<Window, View> v : e.getValue().entrySet()) if (v.getValue().isVisible()) r.put(e.getKey(), key(v.getKey()));
    }
    return r;
  }

  // ---------------------------------------------------------------- the other players' pointers, shown here

  /** Shows another player's pointer: a pointing finger with his name, drawn in the window it points into. */
  public static void show(String who, String where, double x, double y, boolean flash, boolean visible) {
    SwingUtilities.invokeLater(() -> View.show(who, where, x, y, flash, visible));
  }
  /** A flash from the log (stepping through a game sent by email): shown for a few seconds, then gone. */
  public static void markFromLog(String who, String where, double x, double y) {
    SwingUtilities.invokeLater(() -> { View v = View.show(who, where, x, y, true, true); if (v != null) v.hideAfter(3200); });
  }

  /** Where on this screen a place sent by another player is, or null when it has no such window here. */
  /** The module's window the last place found is in: the pointer is drawn inside it (Mark, 17 Nov 2026, "the pointer
   *  floats even above windows that have nothing to do with the module (e.g. Discord)"; 21 Nov 2026, over the module's
   *  other windows too). */
  static Window placeWindow;
  static Point screenPoint(String where, double x, double y) {
    placeWindow = null;
    if ("B".equals(where)) {
      JComponent b = board == null ? null : board.component(); if (b == null || !b.isShowing()) return null;
      Point p = board.fromFraction(x, y); if (p == null) return null;
      SwingUtilities.convertPointToScreen(p, b); placeWindow = SwingUtilities.getWindowAncestor(b); return p;
    }
    if (where == null || !where.startsWith("W:")) return null;
    String k = where.substring(2);
    Window main = null;
    for (Window w : Window.getWindows()) {
      if (!w.isShowing() || View.NAME.equals(w.getName())) continue;
      String wk = key(w);
      if (wk.equals("GamePanel") && main == null) main = w;
      if (wk.equals(k)) {
        Component base = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : w;
        Point p = new Point((int) Math.round(x * base.getWidth()), (int) Math.round(y * base.getHeight()));
        SwingUtilities.convertPointToScreen(p, base); placeWindow = w; return p;
      }
    }
    if (main != null) {   // that window is not open here: the main window, at the same place
      Component base = main instanceof RootPaneContainer ? ((RootPaneContainer) main).getRootPane() : main;
      Point p = new Point((int) Math.round(x * base.getWidth()), (int) Math.round(y * base.getHeight()));
      SwingUtilities.convertPointToScreen(p, base); placeWindow = main; return p;
    }
    return null;
  }

  /**
   * A pointer, drawn inside the window it points into (Mark, Issus Epic, 21 Nov 2026: the pointer showed over windows
   * other than the one it pointed at, and over other programs). It is a layer of that window, not a window of its own,
   * so whatever covers the window covers the pointer too, and it can never stand above another program.
   */
  static final class View extends JComponent {
    static final String NAME = "ccue.pointer";
    /** One per player and per module window it is shown in. */
    static final java.util.Map<String, java.util.Map<Window, View>> views = new java.util.HashMap<>();
    static View show(String who, String where, double x, double y, boolean flash, boolean visible) {
      String k = who == null ? "" : who;
      java.util.Map<Window, View> mine = views.computeIfAbsent(k, z -> new java.util.WeakHashMap<>());
      Point p = visible ? screenPoint(where, x, y) : null; Window owner = p == null ? null : placeWindow;
      if (owner != null && !(owner instanceof RootPaneContainer)) owner = null;   // a window with no layers: not shown
      String was = null; for (java.util.Map.Entry<Window, View> e : mine.entrySet()) if (e.getValue().isVisible()) was = key(e.getKey());
      View use = null;
      for (java.util.Iterator<java.util.Map.Entry<Window, View>> it = mine.entrySet().iterator(); it.hasNext(); ) {
        java.util.Map.Entry<Window, View> e = it.next();
        if (e.getKey() == owner) { use = e.getValue(); continue; }
        e.getValue().setVisible(false);
        if (!e.getKey().isDisplayable()) { e.getValue().detach(); it.remove(); }   // its window closed
      }
      String now = owner == null ? null : key(owner);
      if (!OWN.equals(k) && onPointing != null && !java.util.Objects.equals(was, now)) { try { onPointing.accept(k, now); } catch (RuntimeException ex) { } }
      if (owner == null) return null;
      if (use == null) { use = new View(OWN.equals(k) ? (link == null || link.me() == null ? "" : link.me()) : k, owner); mine.put(owner, use); }
      use.update(p, flash);
      return use;
    }
    final String who; final Window owner; boolean flash; long flashFrom, last;
    final javax.swing.Timer tick = new javax.swing.Timer(40, e -> { if (System.currentTimeMillis() - last > 90_000) setVisible(false); repaint(); if (!isVisible()) ((javax.swing.Timer) e.getSource()).stop(); });
    javax.swing.Timer hideTimer;
    static final int W = 170, H = 130, TIPX = 40, TIPY = 65;   // the fingertip's place: room for the hand above or below it
    View(String who, Window owner) {
      this.who = who; this.owner = owner; setName(NAME);
      setOpaque(false); setSize(W, H); setVisible(false);
      JLayeredPane lp = ((RootPaneContainer) owner).getLayeredPane();
      lp.add(this, JLayeredPane.DRAG_LAYER);
    }
    void detach() { Container c = getParent(); if (c != null) { c.remove(this); c.repaint(getX(), getY(), W, H); } tick.stop(); }
    /** Never in the way: clicks and hovers go to what is under it. */
    @Override public boolean contains(int x, int y) { return false; }
    @Override protected void paintComponent(Graphics g) { paintPointer((Graphics2D) g); }
    static Path2D finger() {
      Path2D f = new Path2D.Double();
      f.moveTo(-4, 0); f.quadTo(0, -4, 4, 0); f.lineTo(4, 22);                 // the index finger
      f.quadTo(9, 18, 13, 22); f.quadTo(18, 19, 21, 24); f.quadTo(26, 22, 28, 28);   // the folded fingers' knuckles
      f.lineTo(28, 40); f.quadTo(24, 52, 12, 52); f.lineTo(2, 52); f.quadTo(-10, 50, -12, 38);
      f.lineTo(-14, 30); f.quadTo(-14, 25, -9, 26); f.lineTo(-4, 31); f.closePath();   // the thumb, and back to the finger
      return f;
    }
    void update(Point p, boolean fl) {
      if (hideTimer != null) { hideTimer.stop(); hideTimer = null; }
      if (fl && !flash) flashFrom = System.currentTimeMillis();
      flash = fl; last = System.currentTimeMillis();
      Container parent = getParent(); if (parent == null) return;
      Point q = new Point(p); SwingUtilities.convertPointFromScreen(q, parent);
      Rectangle old = getBounds();
      setLocation(q.x - TIPX, q.y - TIPY);
      parent.repaint(old.x, old.y, old.width, old.height);
      if (!isVisible()) setVisible(true);
      tick.start(); repaint();
    }
    void hideAfter(int ms) { hideTimer = new javax.swing.Timer(ms, e -> setVisible(false)); hideTimer.setRepeats(false); hideTimer.start(); }
    void paintPointer(Graphics2D g) {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Color c = colour(who), edge = c == null ? null : halo(c);
      boolean down = false; try { down = fromTop != null && fromTop.test(who); } catch (RuntimeException e) { }
      long now = System.currentTimeMillis();
      if (flash) {   // rings pulsing out from the fingertip
        for (int k = 0; k < 2; k++) {
          double ph = (((now - flashFrom) / 700.0) + k * 0.5) % 1.0, rr = (8 + 30 * ph) * SCALE; int a = (int) (220 * (1 - ph));
          Ellipse2D ring = new Ellipse2D.Double(TIPX - rr, TIPY - rr, rr * 2, rr * 2);
          if (edge != null) { g.setStroke(new BasicStroke(5f)); g.setColor(alpha(edge, a * 2 / 3)); g.draw(ring); }
          g.setStroke(new BasicStroke(3f)); g.setColor(c == null ? new Color(235, 30, 30, a) : alpha(c, a));
          g.draw(ring);
        }
      }
      // the finger: a hand pointing up and to the left from below its tip at (TIPX, TIPY), or down and to the left from
      // above it when the player's side is at the top of this view; a hand's colour, outlined in the player's colour
      // (Mark, 30 Nov 2026: "outline in colour of the side - darker for the CiC": the colour is the game's, colourOf)
      AffineTransform at = g.getTransform();
      g.translate(TIPX, TIPY); if (down) g.scale(1, -1); g.rotate(-Math.PI / 5); g.scale(SCALE, SCALE);
      Path2D f = finger();
      g.setColor(new Color(0, 0, 0, 70)); g.translate(2, 2); g.fill(f); g.translate(-2, -2);
      g.setColor(new Color(255, 236, 214)); g.fill(f);
      if (c == null) { g.setStroke(new BasicStroke(2f / (float) SCALE)); g.setColor(new Color(150, 40, 30)); g.draw(f); }
      else {   // the player's colour as the outline, a fine halo outside it for contrast with the board
        g.setStroke(new BasicStroke(5.5f / (float) SCALE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(alpha(edge, 150)); g.draw(f);
        g.setStroke(new BasicStroke(3.5f / (float) SCALE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c); g.draw(f);
      }
      g.setTransform(at);
      if (!who.isEmpty()) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12)); FontMetrics fm = g.getFontMetrics();
        int w = fm.stringWidth(who), x = TIPX + 22, y = down ? TIPY - 38 : TIPY + 38 + fm.getAscent() / 2;
        if (c == null) {
          g.setColor(new Color(150, 30, 25, 225)); g.fill(new RoundRectangle2D.Double(x - 6, y - fm.getAscent() - 2, w + 12, fm.getHeight() + 4, 10, 10));
          g.setColor(Color.WHITE); g.drawString(who, x, y);
        } else {   // just the name, in the player's colour with a halo (no banner: the scroll is the game's, on the board)
          java.awt.Shape t = g.getFont().createGlyphVector(g.getFontRenderContext(), who).getOutline(x, y);
          g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(edge); g.draw(t);
          g.setColor(c); g.fill(t);
        }
      }
    }
    static Color alpha(Color c, int a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a))); }
  }
}
