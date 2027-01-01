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
 * window), as Mark settled it on 1 Jan 2027 ("leave on/off for the simple summary (on by default), Shift for the full popup
 * is always on"): resting on a unit on the battlefield gives a small label (its name and strength) unless the player
 * turned the one setting, <b>Unit summary on hover</b> ({@link #summary()}), off; holding Shift always gives the full
 * details, placed clear of the unit and its neighbours ({@link #place}). The full card never comes on hover alone: a
 * player's old choice (On hover, Off) is never read. Until the player has used Shift on a unit {@link #HINT_USES} times,
 * on any UE module, the label carries a faint second line "Hold Shift for details" ({@link #hint()}, {@link #shownFull()}).
 * The scenario browser's map keeps its full card on hover (Mark, 31 Dec 2026); that is not this class.
 * The same in the bot's turn. Shift is "held" only on its own: Shift with any other key (Shift+F8, Cmd+Shift+Z) or a
 * click (Shift-click picks a Leader) or the wheel (Shift+wheel slides the map) does not open the details, and the details
 * box never sits under the pointer, so the click still lands on the board. The label and the box are their own small
 * windows: the same size on a laptop as on a big screen, never scaled with the map. Nothing here is any game's rules: the
 * game draws the label and the details as before, and asks {@link #full()} which to show.
 */
public final class UnitDetails {
  private UnitDetails() {}
  /** Only SHIFT is in force (v0.223.0); HOVER and OFF stay so older callers compile, and are ignored. */
  public enum Mode { SHIFT, @Deprecated HOVER, @Deprecated OFF }
  /** The one way (v0.223.0: no setting; games take the Unit details choice out of Settings). */
  @Deprecated public static final String[] MODES = { "SHIFT" };
  /** The preference that holds the choice, and the one that marks the one-time move to With Shift key. */
  public static final String PREF = "UNIT_DETAILS_MODE", MOVED = "UNIT_DETAILS_MOVED";

  private static volatile Mode mode = Mode.SHIFT;
  public static Mode mode() { return mode; }
  /** Ignored since v0.223.0: it is always With Shift key. */
  @Deprecated public static void set(Mode m) { mode = Mode.SHIFT; }
  /** With Shift key, whatever was saved (v0.223.0). */
  @Deprecated public static Mode parse(String s) { return Mode.SHIFT; }
  /** The small label when the pointer rests on a unit? The setting Unit summary on hover (on by default; v0.224.0). */
  public static boolean any() { return summary(); }

  // ---------------------------------------------------------------- the one setting and the Shift hint (v0.224.0)

  /** The game's preference for Unit summary on hover: a new name, so no older choice is read. On by default. */
  public static final String SUMMARY_PREF = "UNIT_SUMMARY_ON_HOVER";
  private static volatile boolean summary = true;
  /** Whether the small label shows on rest. Shift gives the full details either way. */
  public static boolean summary() { return summary; }
  /** The game sets it from its preference (Boolean, default true) and when the player changes it. */
  public static void setSummary(boolean on) { if (summary != on) { summary = on; fire(); } }
  /** The label's hint shows until Shift has opened the details this many times (any UE module on the computer). */
  public static int HINT_USES = 3;
  private static final String HINT_NODE = "ccue/unitDetails", HINT_KEY = "shiftUses";
  private static volatile int uses = -1;
  private static volatile boolean countedThisPress, testing;
  private static int uses() {
    if (uses < 0) { try { uses = java.util.prefs.Preferences.userRoot().node(HINT_NODE).getInt(HINT_KEY, 0); } catch (Exception e) { uses = 0; } }
    return uses;
  }
  /** Whether the label carries its second line, {@code ui.unitDetails.hint} ("Hold Shift for details"). */
  public static boolean hint() { return uses() < HINT_USES; }
  /** The game calls this each time it shows the full details for a unit: counted once per press of Shift. */
  public static void shownFull() {
    if (countedThisPress || uses() >= HINT_USES) return;
    countedThisPress = true; uses = uses + 1;
    if (!testing) try { java.util.prefs.Preferences.userRoot().node(HINT_NODE).putInt(HINT_KEY, uses); } catch (Exception ignored) {}
  }
  /** For tests: the count as if the player had used Shift n times (not saved). */
  static void usesForTest(int n) { uses = n; countedThisPress = false; testing = true; }
  /** The full details now (otherwise the small label)? While Shift is held on its own. */
  public static boolean full() { return shiftHeld(); }
  /** Whether the full details show with Shift held or not: only Shift decides (v0.223.0; the mode is ignored). */
  public static boolean full(Mode m, boolean shiftHeld) { return shiftHeld; }

  /**
   * A game's old hover choice: always With Shift key now (v0.223.0; before, an old "None" stayed Off).
   */
  @Deprecated public static Mode fromOld(String oldFullSummaryNone) { return Mode.SHIFT; }
  /** Was the one-time move of a player's old choice; now always With Shift key, reads and writes nothing (v0.223.0). */
  @Deprecated public static Mode migrateOnce(Function<String, String> get, BiConsumer<String, String> put, String old) { return Mode.SHIFT; }

  // ---------------------------------------------------------------- the Shift key, on its own

  /*
   * The full details show only while Shift is physically down, pointer still or moving, and go the moment it is let go
   * (Mark, 1 Jan 2027, on the MacBook: Shift brought the details up but letting go left them, and moving onto another unit
   * brought them up again without Shift). Until v0.219.0 one remembered flag was set by Shift's press and cleared only by
   * its release as the keyboard focus saw it; on a Mac the release can go where the focus does not see it, and the flag
   * then outlived it. Now:
   *  1. every input event anywhere in the application (any window: the board, a detached or 3D board, the details' own
   *     window, a dialog) settles the state from its own modifiers: no Shift in them, not held; seen before any handler
   *     can swallow the event (Toolkit's event listener, never consuming);
   *  2. where the system can be asked (macOS, Windows, on Java 22 or later), the key itself is asked whenever the state
   *     says held, at once and every 100 ms, so a release that reached no window of ours still closes the details;
   *  3. the module's window losing the focus lets Shift go, as before.
   */
  private static volatile boolean shift;
  private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
  private static boolean installed;
  /** Is Shift held on its own now? Asks the key itself where it can ({@link KeyState}), so a lost release never counts. */
  public static boolean shiftHeld() {
    if (shift && KeyState.down() == Boolean.FALSE) setShift(false);
    return shift;
  }
  /** Called (on the event thread) whenever the details should change: Shift pressed or let go, or the setting changed. */
  public static void listen(Runnable r) { if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r); }
  public static void unlisten(Runnable r) { LISTENERS.remove(r); }
  private static void fire() {
    for (Runnable r : LISTENERS) { try { r.run(); } catch (RuntimeException ignored) { } }
  }
  /** Watches the keyboard and the pointer for the whole application (once; never consumes an event). */
  public static synchronized void install() {
    if (installed || GraphicsEnvironment.isHeadless()) return;
    installed = true;
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> { key(e.getID(), e.getKeyCode(), e.getModifiersEx()); return false; });
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (e.getID() == WindowEvent.WINDOW_DEACTIVATED || e.getID() == WindowEvent.WINDOW_LOST_FOCUS) { if (((WindowEvent) e).getOppositeWindow() == null) setShift(false); }   // to another application: Shift let go there
      else if (e instanceof KeyEvent) { KeyEvent k = (KeyEvent) e; key(k.getID(), k.getKeyCode(), k.getModifiersEx()); }
      else if (e instanceof java.awt.event.InputEvent) input(((java.awt.event.InputEvent) e).getModifiersEx());
    }, AWTEvent.WINDOW_EVENT_MASK | AWTEvent.WINDOW_FOCUS_EVENT_MASK | AWTEvent.KEY_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK
        | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.MOUSE_WHEEL_EVENT_MASK);
    WATCH.setRepeats(true);
  }
  /** One key event (the dispatcher's, the application-wide listener's, and tests'). */
  static void key(int id, int code, int modsEx) {
    int others = modsEx & OTHERS;
    if (code == KeyEvent.VK_SHIFT) {
      if (id == KeyEvent.KEY_PRESSED) { if (!shift && others == 0) setShift(true); }
      else if (id == KeyEvent.KEY_RELEASED) setShift(false);
    } else if (id == KeyEvent.KEY_PRESSED && code != KeyEvent.VK_UNDEFINED) setShift(false);   // a combination: not "Shift held"
    else input(modsEx);
  }
  /** Any other input event (pointer moved, dragged, entered, pressed; a key let go): its own modifiers say whether Shift is
   *  down. Without Shift, not held, whatever was remembered; with Shift and a button or another key, not held on its own. */
  static void input(int modsEx) {
    if ((modsEx & java.awt.event.InputEvent.SHIFT_DOWN_MASK) == 0) setShift(false);
  }
  private static final int OTHERS = java.awt.event.InputEvent.CTRL_DOWN_MASK | java.awt.event.InputEvent.META_DOWN_MASK | java.awt.event.InputEvent.ALT_DOWN_MASK
      | java.awt.event.InputEvent.ALT_GRAPH_DOWN_MASK | java.awt.event.InputEvent.BUTTON1_DOWN_MASK | java.awt.event.InputEvent.BUTTON2_DOWN_MASK | java.awt.event.InputEvent.BUTTON3_DOWN_MASK;
  /** A click or the wheel while Shift is held is the game's own Shift-click or Shift+wheel: the details close until Shift
   *  is pressed again. The game calls this from its press and wheel handlers. */
  public static void used() { setShift(false); }
  static void setShift(boolean on) {
    if (on && KeyState.down() == Boolean.FALSE) on = false;   // the system says it is already up
    if (shift != on) { shift = on; if (on) watchStart(); else { watchStop(); countedThisPress = false; } fire(); }
  }
  /** While Shift counts as held: the key itself asked every 100 ms (where it can be), so the details go with it. */
  private static final javax.swing.Timer WATCH = new javax.swing.Timer(100, e -> { if (shift && KeyState.down() == Boolean.FALSE) setShift(false); if (!shift) ((javax.swing.Timer) e.getSource()).stop(); });
  private static void watchStart() { if (KeyState.available() && !GraphicsEnvironment.isHeadless()) EventQueue.invokeLater(WATCH::start); }
  private static void watchStop() { EventQueue.invokeLater(WATCH::stop); }

  /**
   * Is the Shift key physically down now, asked of the system itself: macOS {@code CGEventSourceFlagsState}, Windows
   * {@code GetAsyncKeyState}, through Java's foreign function interface (Java 22 or later; Vassal 3.8 ships Java 21 or
   * later, Mark's Mac 25). Null when it cannot be asked (older Java, Linux, any failure): the events alone decide then.
   * Nothing here is sent anywhere; only the one key's state is read. Written with reflection so that games still build
   * for Java 11. {@code -Dccue.keyState=false} turns it off; tests set {@link #override}.
   */
  public static final class KeyState {
    private KeyState() {}
    /** Tests: the key's state as the system would say (null: cannot be asked). */
    public static volatile java.util.function.Supplier<Boolean> override;
    private static volatile boolean tried; private static java.lang.invoke.MethodHandle handle; private static int kind;   // 1 macOS, 2 Windows
    public static boolean available() { return override != null || (init() && handle != null); }
    public static Boolean down() {
      java.util.function.Supplier<Boolean> o = override;
      if (o != null) return o.get();
      if (!init() || handle == null) return null;
      try {
        if (kind == 1) return (((Long) handle.invokeWithArguments(0)) & 0x20000L) != 0;   // combined session state; kCGEventFlagMaskShift
        return (((Short) handle.invokeWithArguments(0x10)) & 0x8000) != 0;   // VK_SHIFT, high bit: down now
      } catch (Throwable t) { handle = null; return null; }
    }
    /** Which way it was asked, for a report's debug details. */
    public static String how() { init(); return handle == null ? "events only" : kind == 1 ? "events + macOS key state" : "events + Windows key state"; }
    private static synchronized boolean init() {
      if (tried) return true;
      tried = true;
      if ("false".equals(System.getProperty("ccue.keyState"))) return true;
      try {
        if (Runtime.version().feature() < 22) return true;
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        int k = os.contains("mac") ? 1 : os.contains("win") ? 2 : 0;
        if (k == 0) return true;
        Class<?> linkerC = Class.forName("java.lang.foreign.Linker"), lookupC = Class.forName("java.lang.foreign.SymbolLookup"),
            arenaC = Class.forName("java.lang.foreign.Arena"), fdC = Class.forName("java.lang.foreign.FunctionDescriptor"),
            layoutC = Class.forName("java.lang.foreign.MemoryLayout"), vlC = Class.forName("java.lang.foreign.ValueLayout"),
            segC = Class.forName("java.lang.foreign.MemorySegment"), optC = Class.forName("java.lang.foreign.Linker$Option");
        Object linker = linkerC.getMethod("nativeLinker").invoke(null);
        Object arena = arenaC.getMethod("global").invoke(null);
        String lib = k == 1 ? "/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices" : "user32";
        Object lookup = lookupC.getMethod("libraryLookup", String.class, arenaC).invoke(null, lib, arena);
        Object found = lookupC.getMethod("find", String.class).invoke(lookup, k == 1 ? "CGEventSourceFlagsState" : "GetAsyncKeyState");
        Object sym = ((Optional<?>) found).orElse(null);
        if (sym == null) return true;
        Object ret = vlC.getField(k == 1 ? "JAVA_LONG" : "JAVA_SHORT").get(null), arg = vlC.getField("JAVA_INT").get(null);
        Object args = java.lang.reflect.Array.newInstance(layoutC, 1); java.lang.reflect.Array.set(args, 0, arg);
        Object fd = fdC.getMethod("of", layoutC, args.getClass()).invoke(null, ret, args);
        Object opts = java.lang.reflect.Array.newInstance(optC, 0);
        handle = (java.lang.invoke.MethodHandle) linkerC.getMethod("downcallHandle", segC, fdC, opts.getClass()).invoke(linker, sym, fd, opts);
        kind = k;
        down();   // asked once now: a failure leaves the events alone
      } catch (Throwable t) { handle = null; }
      return true;
    }
  }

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

  /** The setting's and the hint's words in English (keys {@code ui.unitDetails.*}, new in v0.224.0); games copy them into
   *  every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.unitDetails.summary", "Unit summary on hover");
    m.put("ui.unitDetails.summaryTip", "Rest the pointer on a unit for its name and strength. Hold Shift at any time for its full details.");
    m.put("ui.unitDetails.hint", "Hold Shift for details");
    EN = Collections.unmodifiableMap(m);
  }
}
