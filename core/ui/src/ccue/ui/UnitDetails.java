// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;


import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.awt.geom.Point2D;
import java.util.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Unit details with the Shift key (Mark, 31 Dec 2026, "Build as shown" on the mock-up at the MacBook's 1283 x 720
 * window). One setting in every game, <b>Unit details</b>:
 * <ul>
 * <li>{@link Mode#SHIFT} With Shift key (default): resting on a unit gives a small label (its name and strength); holding
 * Shift gives the full details, placed clear of the unit and its neighbours ({@link #place}).</li>
 * <li>{@link Mode#HOVER} On hover: the full details at once.</li>
 * <li>{@link Mode#OFF} Off: nothing.</li>
 * </ul>
 * The same in the bot's turn. Shift is "held" only on its own: Shift with any other key (Shift+F8, Cmd+Shift+Z) or a
 * click (Shift-click picks a Leader) or the wheel (Shift+wheel slides the map) does not open the details, and the details
 * box never sits under the pointer, so the click still lands on the board. The label and the box are their own small
 * windows: the same size on a laptop as on a big screen, never scaled with the map. Nothing here is any game's rules: the
 * game draws the label and the details as before, and asks {@link #full()} which to show.
 */
public final class UnitDetails {
  private UnitDetails() {}
  public enum Mode { SHIFT, HOVER, OFF }
  /** The setting's choices in Settings' order. */
  public static final String[] MODES = { "SHIFT", "HOVER", "OFF" };
  /** The preference that holds the choice, and the one that marks the one-time move to With Shift key. */
  public static final String PREF = "UNIT_DETAILS_MODE", MOVED = "UNIT_DETAILS_MOVED";

  private static volatile Mode mode = Mode.SHIFT;
  public static Mode mode() { return mode; }
  public static void set(Mode m) { Mode was = mode; mode = m == null ? Mode.SHIFT : m; if (was != mode) fire(); }
  /** The mode named (SHIFT, HOVER, OFF), With Shift key for anything else. */
  public static Mode parse(String s) {
    if (s != null) for (Mode m : Mode.values()) if (m.name().equalsIgnoreCase(s.trim())) return m;
    return Mode.SHIFT;
  }
  /** Anything shown when the pointer rests on a unit? */
  public static boolean any() { return mode != Mode.OFF; }
  /** The full details now (otherwise the small label)? */
  public static boolean full() { return full(mode, shift); }
  public static boolean full(Mode m, boolean shiftHeld) { return m == Mode.HOVER || (m == Mode.SHIFT && shiftHeld); }

  /**
   * A game's old three-way hover choice (Full / Summary / None) as the new setting, once: an old "None" stays Off; Full
   * and Summary both become With Shift key, the new default (Mark's pick).
   */
  public static Mode fromOld(String oldFullSummaryNone) {
    return oldFullSummaryNone != null && oldFullSummaryNone.trim().equalsIgnoreCase("NONE") ? Mode.OFF : Mode.SHIFT;
  }
  /** Once per player: the choice is set from the old one ({@link #fromOld}) and a mark says it was done. {@code old} is
   *  the game's old choice as FULL, SUMMARY or NONE (null when it had none). Returns the mode in force. */
  public static Mode migrateOnce(Function<String, String> get, BiConsumer<String, String> put, String old) {
    if (get.apply(MOVED) == null || get.apply(MOVED).isEmpty()) { Mode m = fromOld(old); put.accept(PREF, m.name()); put.accept(MOVED, "1"); set(m); return mode; }
    set(parse(get.apply(PREF))); return mode;
  }

  // ---------------------------------------------------------------- the Shift key, on its own

  private static volatile boolean shift;
  private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
  private static boolean installed;
  /** Is Shift held on its own now? */
  public static boolean shiftHeld() { return shift; }
  /** Called (on the event thread) whenever the details should change: Shift pressed or let go, or the setting changed. */
  public static void listen(Runnable r) { if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r); }
  public static void unlisten(Runnable r) { LISTENERS.remove(r); }
  private static void fire() { for (Runnable r : LISTENERS) { try { r.run(); } catch (RuntimeException ignored) { } } }
  /** Watches the keyboard for the whole application (once; never consumes a key). */
  public static synchronized void install() {
    if (installed || GraphicsEnvironment.isHeadless()) return;
    installed = true;
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> { key(e.getID(), e.getKeyCode(), e.getModifiersEx()); return false; });
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (e.getID() == WindowEvent.WINDOW_DEACTIVATED) setShift(false);   // Shift let go in another application
    }, AWTEvent.WINDOW_EVENT_MASK);
  }
  /** One key event (the dispatcher's, and tests'). */
  static void key(int id, int code, int modsEx) {
    int others = modsEx & (java.awt.event.InputEvent.CTRL_DOWN_MASK | java.awt.event.InputEvent.META_DOWN_MASK | java.awt.event.InputEvent.ALT_DOWN_MASK
        | java.awt.event.InputEvent.ALT_GRAPH_DOWN_MASK | java.awt.event.InputEvent.BUTTON1_DOWN_MASK | java.awt.event.InputEvent.BUTTON2_DOWN_MASK | java.awt.event.InputEvent.BUTTON3_DOWN_MASK);
    if (code == KeyEvent.VK_SHIFT) {
      if (id == KeyEvent.KEY_PRESSED) { if (!shift && others == 0) setShift(true); }
      else if (id == KeyEvent.KEY_RELEASED) setShift(false);
    } else if (id == KeyEvent.KEY_PRESSED && code != KeyEvent.VK_UNDEFINED) setShift(false);   // a combination: not "Shift held"
  }
  /** A click or the wheel while Shift is held is the game's own Shift-click or Shift+wheel: the details close until Shift
   *  is pressed again. The game calls this from its press and wheel handlers. */
  public static void used() { setShift(false); }
  static void setShift(boolean on) { if (shift != on) { shift = on; fire(); } }

  // ---------------------------------------------------------------- where the details go

  /** How far round the unit is kept clear, in hex radii from its centre across (its hex and its neighbours'). */
  public static final double KEEP_R = 2.7;
  /**
   * Where the details box of size {@code d} goes, in the same coordinates as {@code unit} and {@code bounds} (screen):
   * beside the unit's hex and its neighbours, never over them: right, then left, then above, then below, kept inside
   * {@code bounds} (the module's window: the box may go over the side panels, because at the MacBook's size the battlefield
   * is narrower than the box). {@code hexR} is a hex's radius in those coordinates. When nothing fits, the side with the
   * most room, inside the bounds.
   */
  public static Point place(Dimension d, Point2D unit, double hexR, Rectangle bounds) {
    Rectangle keep = keep(unit, hexR);
    int cy = (int) Math.round(unit.getY()) - d.height / 2, cx = (int) Math.round(unit.getX()) - d.width / 2, gap = 8;
    Point[] tries = { new Point(keep.x + keep.width + gap, cy), new Point(keep.x - gap - d.width, cy),
        new Point(cx, keep.y - gap - d.height), new Point(cx, keep.y + keep.height + gap) };
    Point best = null; long bestOver = Long.MAX_VALUE;
    for (Point t : tries) {
      Point q = inside(t, d, bounds);
      Rectangle r = new Rectangle(q, d).intersection(keep);
      long over = r.isEmpty() ? 0 : (long) r.width * r.height;
      if (over == 0) return q;
      if (over < bestOver) { bestOver = over; best = q; }
    }
    return best;
  }
  /** The ground kept clear: the unit's hex and its neighbours. */
  public static Rectangle keep(Point2D unit, double hexR) {
    int w = (int) Math.round(2 * KEEP_R * hexR), h = (int) Math.round(2 * (KEEP_R - 0.2) * hexR);
    return new Rectangle((int) Math.round(unit.getX()) - w / 2, (int) Math.round(unit.getY()) - h / 2, w, h);
  }
  static Point inside(Point p, Dimension d, Rectangle b) {
    return new Point(Math.max(b.x + 4, Math.min(p.x, b.x + b.width - d.width - 4)), Math.max(b.y + 4, Math.min(p.y, b.y + b.height - d.height - 4)));
  }

  /** The setting's words in English (keys {@code ui.unitDetails.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.unitDetails.label", "Unit details");
    m.put("ui.unitDetails.SHIFT", "With Shift key");
    m.put("ui.unitDetails.HOVER", "On hover");
    m.put("ui.unitDetails.OFF", "Off");
    m.put("ui.unitDetails.tip", "Rest the pointer on a unit for its name and strength; hold Shift for its full details. On hover shows the full details at once.");
    EN = Collections.unmodifiableMap(m);
  }
}
