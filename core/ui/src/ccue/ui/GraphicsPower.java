// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Light graphics on computers without the power (Mark, 17 Dec 2026: "can we disable some options, like the more intensive
 * graphics on computers that don't have the horsepower"; "not just allow - actually turn off and grey out the option to
 * switch it on"). Core standard "Light graphics on slow computers".
 *
 * <p>The game names its heavy options (animation, the tilted 3D battlefield, figures, the battle close-up, dice thrown onto
 * the battlefield …). While {@link #light()} is true each of them reads as off and is shown greyed in its menu and in
 * Preferences, with {@link #reason()} as its hover; the player's own saved choice is kept and comes back when the computer
 * is judged fast enough again.
 *
 * <p>How a computer is judged (Mark, 1 Jan 2027, 23:26: "When I say "setup", I mean "Preferences" or even just during the
 * initial install"; core v0.246.0): once, the first time a UE module is opened on this computer, before any battle,
 * {@link #measure} times a battlefield-like drawing on a background thread (no window, nothing on the screen), counting
 * only the module's own work (the thread's processor time, core v0.247.0), never time other programs take. A slow
 * result is timed again a few seconds later, up to {@link #REMEASURE_TRIES} times, and only a drawing slow every time
 * answers "slow" (unclear: full graphics). The answer is kept for this computer ({@link #PREF_NODE}) and is never worked out
 * again: not at the next opening, not at a battle's set-up, not in play. Nothing during play can change the graphics; only
 * the player's {@link Mode} in Settings does. {@link #frame} does nothing (kept so the games' calls still compile). The
 * verdicts earlier versions saved in each game's own preference are dropped ({@link #restore} clears them).
 */
public final class GraphicsPower {
  private GraphicsPower() {}

  /** Preferences › Graphics: Automatic (judged on this computer) / Full / Light. */
  public enum Mode { AUTO, FULL, LIGHT }

  /** A timed battlefield drawing slower than this (ms) is a slow computer: an animation would run under ~20 frames a second
   *  once the moving pieces are drawn on top. ({@link #typicalFrame} at 2880×1750 takes ~40 ms on a 4-core cloud machine
   *  with no graphics chip, 16 ms at 1440×875.) */
  public static final double SLOW_MEASURE_MS = 50;
  /** No longer used (v0.246.0: frames in play never judge); kept for games that still name them. */
  public static final double SLOW_FRAME_MS = 60;
  public static final int FRAMES = 90;
  /** A slow first timing is timed again this often (ms), this many times; a quick one ends it (full graphics). */
  static long REMEASURE_MS = 2_000; static int REMEASURE_TRIES = 3;
  /** Where this computer's one answer is kept (Java user preferences, shared by every UE module: it is the computer's speed). */
  static String PREF_NODE = "ccue/graphicsPower2";   // v0.247.0: a new name, so v0.246.0's clock-time answers ("ccue/graphicsPower", a busy computer judged slow for good) are dropped and checked once more
  /** The answer kept by v0.246.0 (clock time): never read; removed when the new check is kept. */
  static String OLD_PREF_NODE = "ccue/graphicsPower";
  private static final String CHECKED = "checked", SLOW = "slow";
  private static volatile boolean clearSaved, decided;

  private static volatile Mode mode = Mode.AUTO;
  private static volatile boolean measuredSlow;
  private static volatile double measuredMs = -1;
  private static final List<Runnable> listeners = new ArrayList<>();
  private static Consumer<Boolean> saver;

  /** Are the heavy options off (and greyed) now? */
  public static boolean light() {
    switch (mode) {
      case FULL: return false;
      case LIGHT: return true;
      default: return judgedSlow();
    }
  }
  /** Has this computer been judged too slow (whatever the Mode says)? */
  public static boolean judgedSlow() { return measuredSlow; }
  public static Mode mode() { return mode; }
  public static void setMode(Mode m) { boolean was = light(); mode = m == null ? Mode.AUTO : m; changed(was); }
  /** The game's stored verdict from earlier sessions (its own preference), read at start-up. */
  public static void restore(boolean slowBefore) {   // from v0.245.0 every session is judged afresh: an old "slow" is cleared, not used
    if (!slowBefore) return;
    Consumer<Boolean> sv = saver;
    if (sv != null) sv.accept(false); else clearSaved = true;
  }
  /** Where the game keeps its old stored verdict: told {@code false} once to clear a verdict an earlier version saved (no
   *  verdict is saved any more). */
  public static void setSaver(Consumer<Boolean> s) { saver = s; if (s != null && clearSaved) { clearSaved = false; s.accept(false); } }
  /** Told whenever {@link #light()} changes (on whatever thread judged it: hop to the EDT before touching Swing). */
  public static synchronized void addListener(Runnable r) { listeners.add(r); }
  public static synchronized void removeListener(Runnable r) { listeners.remove(r); }

  /** The hover for a greyed option: why it is off and where to change that. The game may supply its own wording. */
  public static String reason() {
    if (mode == Mode.LIGHT) return "Off: " + ccue.setup.Settings.name() + " › Graphics is set to Light.";
    return "Off: this computer drew the battlefield too slowly when the module was first opened (" + ccue.setup.Settings.name() + " › Graphics: Full to switch it back on).";
  }
  /** What was measured, for the error log and the test report ("drawing 12 ms"). */
  public static String summary() {
    return "graphics " + mode + (light() ? " LIGHT" : " full") + ": drawing " + ms(measuredMs) + (countsOwnWork() ? " (own work)" : " (clock)")
        + (measuredMs < 0 && decided ? " (checked when first opened on this computer)" : "");
  }
  private static String ms(double v) { return v < 0 ? "not measured" : Math.round(v) + " ms"; }

  /**
   * Time the game's drawing of its battlefield, {@code w}×{@code h}, on a background thread: one drawing to warm up, then
   * five timed; the second quickest decides (other work only slows a drawing, never speeds it). Pass the size in screen
   * pixels (a Retina screen draws twice each way). Only the first time on this computer: after that it reads the kept answer
   * and returns null (and later calls in the session do nothing). A slow result is timed again every {@link #REMEASURE_MS} ms,
   * up to {@link #REMEASURE_TRIES} times; a quick one ends it with full graphics. {@code done} (may be null) runs afterwards.
   * Never on the EDT.
   */
  public static Thread measure(int w, int h, Consumer<Graphics2D> paint, Runnable done) {
    if (decided) return null;
    decided = true;
    java.util.prefs.Preferences pr = prefs();
    if (pr != null && pr.getBoolean(CHECKED, false)) {   // checked once already on this computer: never again (Mark, 23:26)
      boolean was = light(); measuredSlow = pr.getBoolean(SLOW, false); changed(was);
      if (done != null) done.run();
      return null;
    }
    Thread t = new Thread(() -> {
      boolean ok = false;
      try {
        measureNow(w, h, paint);
        for (int i = 0; i < REMEASURE_TRIES && measuredSlow; i++) {   // slow: the computer may only be busy for now, so look again
          Thread.sleep(REMEASURE_MS);
          measureNow(w, h, paint);
        }
        ok = true;
      }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      catch (Throwable e) { /* a drawing that fails says nothing about speed */ }
      if (ok && measuredSlow && !countsOwnWork()) ok = false;   // slow by the clock alone (a Java without processor time): used now, not kept, so a busy spell is not kept for good
      if (ok && pr != null) try { pr.putBoolean(SLOW, measuredSlow); pr.putBoolean(CHECKED, true); pr.flush(); dropOld(); } catch (Exception e) { /* kept for this session only */ }
      if (done != null) done.run();
    }, "ccue-graphics-power");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    return t;
  }
  /** The clock of the timed drawing (ns): the drawing thread's own processor time, so only the module's own work counts,
   *  never the time other programs take the processor from it (core v0.247.0: the clock time judged a fast computer slow
   *  while it was busy, and since the check runs once, the mistake stuck). Clock time only where Java cannot give it. */
  /** Drawings per timed reading (their mean is the reading). */
  static int BATCH = 4;
  static java.util.function.LongSupplier clock = GraphicsPower::cpuOrWall;
  private static long now() { return clock.getAsLong(); }
  private static final java.lang.management.ThreadMXBean THREADS = threads();
  private static java.lang.management.ThreadMXBean threads() {
    try {
      java.lang.management.ThreadMXBean b = java.lang.management.ManagementFactory.getThreadMXBean();
      if (!b.isCurrentThreadCpuTimeSupported()) return null;
      if (!b.isThreadCpuTimeEnabled()) b.setThreadCpuTimeEnabled(true);
      return b.getCurrentThreadCpuTime() >= 0 ? b : null;
    } catch (Throwable e) { return null; }
  }
  /** Whether the check counts processor time (false: clock time, on a Java without it). */
  public static boolean countsOwnWork() { return THREADS != null; }
  private static long cpuOrWall() {
    if (THREADS != null) { long c = THREADS.getCurrentThreadCpuTime(); if (c >= 0) return c; }
    return System.nanoTime();
  }
  /** As {@link #measure}, on the caller's thread (tests). Returns the time that decided, in ms. */
  public static double measureNow(int w, int h, Consumer<Graphics2D> paint) {
    BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB_PRE);
    double[] t = new double[5];
    for (int i = -1; i < t.length; i++) {
      Graphics2D g = img.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      long t0 = now();
      try { for (int j = 0; j < BATCH; j++) paint.accept(g); } finally { g.dispose(); }
      if (i >= 0) t[i] = (now() - t0) / 1e6 / BATCH;   // several drawings per reading: Windows counts processor time in ~16 ms steps
    }
    Arrays.sort(t);
    double med = t[1];   // the second quickest: other work on the computer (a module still loading) only ever slows a drawing
    boolean was = light();
    measuredMs = med; measuredSlow = med > SLOW_MEASURE_MS;
    changed(was);
    return med;
  }

  /** Does nothing since v0.246.0: nothing during play changes the graphics (Mark, 1 Jan 2027, 23:25-23:26). Kept so the
   *  games' calls still compile; drop them when convenient. */
  public static void frame(long nanos) {}

  /**
   * A drawing like one frame of a battlefield, for games that cannot draw their own off the screen: a board picture scaled
   * to {@code w}×{@code h} (bilinear, as the games draw theirs), 240 smoothed pieces with a shadow and a number, and 40
   * lines of text. Built once per size; the measured part is only the drawing.
   */
  public static Consumer<Graphics2D> typicalFrame(int w, int h) {
    BufferedImage board = new BufferedImage(Math.max(1, w * 3 / 4), Math.max(1, h * 3 / 4), BufferedImage.TYPE_INT_ARGB_PRE);
    { Graphics2D b = board.createGraphics();
      b.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x6f8f4f), board.getWidth(), board.getHeight(), new java.awt.Color(0xc9b77d)));
      b.fillRect(0, 0, board.getWidth(), board.getHeight()); b.dispose(); }
    java.awt.Font f = new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 13);
    return g -> {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.drawImage(board, 0, 0, w, h, null);
      g.setFont(f);
      java.util.Random r = new java.util.Random(7);
      for (int i = 0; i < 240; i++) {
        int x = r.nextInt(Math.max(1, w - 30)), y = r.nextInt(Math.max(1, h - 30));
        g.setColor(new java.awt.Color(0, 0, 0, 70)); g.fillRoundRect(x + 3, y + 3, 26, 26, 6, 6);
        g.setColor(i % 2 == 0 ? new java.awt.Color(0x2d4b8e) : new java.awt.Color(0xb22a2a)); g.fillRoundRect(x, y, 26, 26, 6, 6);
        g.setColor(java.awt.Color.WHITE); g.drawString(Integer.toString(1 + i % 4), x + 9, y + 18);
      }
      g.setColor(java.awt.Color.BLACK);
      for (int i = 0; i < 40; i++) g.drawString("Line infantry battles: 3 dice, 1 hit, 1 flag", 10, 16 + i * 16);
    };
  }

  /** Forgets this computer's kept answer, so the next {@link #measure} times it again (tests; a game may offer it in
   *  Settings as "check this computer again"). */
  public static void forgetCheck() { java.util.prefs.Preferences pr = prefs(); if (pr != null) try { pr.remove(CHECKED); pr.remove(SLOW); pr.flush(); } catch (Exception e) { /* nothing kept */ } }
  private static void dropOld() { try { java.util.prefs.Preferences r = java.util.prefs.Preferences.userRoot(); if (r.nodeExists(OLD_PREF_NODE)) { r.node(OLD_PREF_NODE).removeNode(); r.flush(); } } catch (Exception e) { /* harmless: never read */ } }
  private static java.util.prefs.Preferences prefs() { try { return java.util.prefs.Preferences.userRoot().node(PREF_NODE); } catch (Throwable e) { return null; } }
  /** For tests: forget every verdict and the mode (not the kept answer: {@link #forgetCheck}). */
  public static void reset() {
    mode = Mode.AUTO; measuredSlow = false; measuredMs = -1;
    saver = null; clearSaved = false; decided = false;
  }

  private static void changed(boolean was) {
    if (was == light()) return;
    List<Runnable> ls;
    synchronized (GraphicsPower.class) { ls = new ArrayList<>(listeners); }
    for (Runnable r : ls) r.run();
  }
}
