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
 * <p>How a computer is judged: {@link #measure} times the game's own drawing of its battlefield on a background thread
 * (no window, nothing on the screen), and {@link #frame} watches the real frames drawn while something moves. Either one
 * that is too slow makes the session light. Every session is judged afresh: no verdict is carried to the next opening, and
 * one busy spell (a build running beside the game) does not decide it, as real frames must be slow in windows at least
 * {@link #SUSTAIN_MS} apart, and fast frames later in the session lift the verdict again (Mark, 1 Jan 2027: Ancients games
 * slowed after a busy spell had saved "slow" for good; core v0.245.0). The player's own choice is the {@link Mode}:
 * Automatic (the default), Full (never light) or Light (always), kept by the game as before.
 */
public final class GraphicsPower {
  private GraphicsPower() {}

  /** Preferences › Graphics: Automatic (judged on this computer) / Full / Light. */
  public enum Mode { AUTO, FULL, LIGHT }

  /** A timed battlefield drawing slower than this (ms) is a slow computer: an animation would run under ~20 frames a second
   *  once the moving pieces are drawn on top. ({@link #typicalFrame} at 2880×1750 takes ~40 ms on a 4-core cloud machine
   *  with no graphics chip, 16 ms at 1440×875.) */
  public static final double SLOW_MEASURE_MS = 50;
  /** Real frames: once {@link #FRAMES} have been drawn while something moves, a slow computer is one whose median frame
   *  took longer than this. */
  public static final double SLOW_FRAME_MS = 60;
  public static final int FRAMES = 90;
  /** Slow frames decide only when windows of {@link #FRAMES} frames this far apart (ms) are all slow: a short busy spell
   *  never makes the session light. */
  public static final long SUSTAIN_MS = 30_000;
  /** This many windows of quick frames in a row lift a light verdict again within the session. */
  public static final int RECOVER_WINDOWS = 2;
  /** A slow timed drawing is timed again this often (ms), this many times, while it stays slow: the last one decides. */
  static long REMEASURE_MS = 60_000; static int REMEASURE_TRIES = 3;
  /** The clock (ms); tests replace it. */
  static java.util.function.LongSupplier clock = System::currentTimeMillis;
  private static long slowSince = -1;
  private static int fastWindows;
  private static volatile boolean clearSaved;

  private static volatile Mode mode = Mode.AUTO;
  private static volatile boolean measuredSlow, framesSlow;
  private static volatile double measuredMs = -1, frameMs = -1;
  private static final List<Runnable> listeners = new ArrayList<>();
  private static Consumer<Boolean> saver;
  private static final double[] frames = new double[FRAMES];
  private static int nFrames;

  /** Are the heavy options off (and greyed) now? */
  public static boolean light() {
    switch (mode) {
      case FULL: return false;
      case LIGHT: return true;
      default: return judgedSlow();
    }
  }
  /** Has this computer been judged too slow (whatever the Mode says)? */
  public static boolean judgedSlow() { return measuredSlow || framesSlow; }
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
    return "Off: this computer draws the battlefield too slowly for it (" + ccue.setup.Settings.name() + " › Graphics: Full to switch it back on).";
  }
  /** What was measured, for the error log and the test report ("drawing 12 ms, frames 9 ms"). */
  public static String summary() {
    return "graphics " + mode + (light() ? " LIGHT" : " full") + ": drawing " + ms(measuredMs) + ", frames " + ms(frameMs)
        + (framesSlow ? ", frames slow for " + SUSTAIN_MS / 1000 + " s or more" : "");
  }
  private static String ms(double v) { return v < 0 ? "not measured" : Math.round(v) + " ms"; }

  /**
   * Time the game's drawing of its battlefield, {@code w}×{@code h}, on a background thread: one drawing to warm up, then
   * five timed; the second quickest decides (other work only slows a drawing, never speeds it). Pass the size in screen
   * pixels (a Retina screen draws twice each way). A slow result is timed again each minute, up to three times, and the
   * latest decides (a computer busy at start-up is not judged slow for the session). {@code done} (may be null) runs on that
   * thread after the first timing's retries. Never on the EDT.
   */
  public static Thread measure(int w, int h, Consumer<Graphics2D> paint, Runnable done) {
    Thread t = new Thread(() -> {
      try {
        measureNow(w, h, paint);
        for (int i = 0; i < REMEASURE_TRIES && measuredSlow; i++) {   // slow: the computer may only be busy for now, so look again
          Thread.sleep(REMEASURE_MS);
          measureNow(w, h, paint);
        }
      }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      catch (Throwable e) { /* a drawing that fails says nothing about speed */ }
      if (done != null) done.run();
    }, "ccue-graphics-power");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    return t;
  }
  /** As {@link #measure}, on the caller's thread (tests). Returns the time that decided, in ms. */
  public static double measureNow(int w, int h, Consumer<Graphics2D> paint) {
    BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB_PRE);
    double[] t = new double[5];
    for (int i = -1; i < t.length; i++) {
      Graphics2D g = img.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      long t0 = System.nanoTime();
      try { paint.accept(g); } finally { g.dispose(); }
      if (i >= 0) t[i] = (System.nanoTime() - t0) / 1e6;
    }
    Arrays.sort(t);
    double med = t[1];   // the second quickest: other work on the computer (a module still loading) only ever slows a drawing
    boolean was = light();
    measuredMs = med; measuredSlow = med > SLOW_MEASURE_MS;
    changed(was);
    return med;
  }

  /** A real frame drawn while something moved (an animation, a throw, a walk): its painting time in nanoseconds. Cheap;
   *  call from the game's paint. Each window of {@link #FRAMES} frames is judged by its median: slow windows at least
   *  {@link #SUSTAIN_MS} apart, with no quick one between, make the session light; {@link #RECOVER_WINDOWS} quick windows
   *  in a row lift it (the timed drawing's verdict too). Nothing is saved. */
  public static void frame(long nanos) {
    double med;
    synchronized (frames) {
      frames[nFrames++ % FRAMES] = nanos / 1e6;
      if (nFrames % FRAMES != 0) return;
      double[] c = frames.clone(); Arrays.sort(c); med = c[FRAMES / 2];
    }
    frameMs = med;
    boolean was = light();
    long now = clock.getAsLong();
    synchronized (frames) {
      if (med > SLOW_FRAME_MS) {
        fastWindows = 0;
        if (slowSince < 0) slowSince = now;
        else if (now - slowSince >= SUSTAIN_MS) framesSlow = true;
      } else {
        slowSince = -1;
        if (++fastWindows >= RECOVER_WINDOWS && (framesSlow || measuredSlow)) { framesSlow = false; measuredSlow = false; fastWindows = 0; }
      }
    }
    changed(was);
  }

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

  /** For tests: forget every verdict and the mode. */
  public static void reset() {
    mode = Mode.AUTO; measuredSlow = framesSlow = false; measuredMs = frameMs = -1;
    synchronized (frames) { nFrames = 0; slowSince = -1; fastWindows = 0; }
    saver = null; clearSaved = false; clock = System::currentTimeMillis;
  }

  private static void changed(boolean was) {
    if (was == light()) return;
    List<Runnable> ls;
    synchronized (GraphicsPower.class) { ls = new ArrayList<>(listeners); }
    for (Runnable r : ls) r.run();
  }
}
