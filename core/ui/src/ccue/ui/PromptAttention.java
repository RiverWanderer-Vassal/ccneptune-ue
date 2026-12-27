// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.function.LongSupplier;
import java.util.prefs.Preferences;
import javax.swing.*;

/**
 * The prompt strip says when the game waits for this screen's answer (core standard "The game's question is hard to miss";
 * Mark, 22 Dec 2026, from a tester's first full game: "quite fluid once you get used to checking the top bar for boxes its
 * waiting on a response too").
 *
 * <p>When the game stops for an answer from this screen (the game calls {@link #waiting} with a new key: an opponent's
 * attack, battle back, a Leader check, a retreat, take ground, the end of a turn …), the strip's edge pulses gold, then
 * stays gold until the answer is given ({@link #waiting} with null). Only painted, inside the strip's own edge: nothing
 * changes size, so the battlefield never moves (core standard "Steady battlefield").
 *
 * <p>How strong: {@link Mode#FIRST_GAMES} (the default) gives three pulses in a player's first {@link #FIRST_GAMES_COUNT}
 * games of this module on this computer ({@link #gameStarted}), then one; {@link Mode#ALWAYS} three every time;
 * {@link Mode#NEVER} nothing. On a computer running light graphics ({@link GraphicsPower#light()}) the edge turns gold with
 * no pulse. The game offers the Mode in its own settings.
 */
public final class PromptAttention {
  /** Settings: draw the eye to the game's questions in my first games (strongly, then gently) / always / never. */
  public enum Mode { FIRST_GAMES, ALWAYS, NEVER }
  /** Games of a module, on this computer, that get the three pulses under {@link Mode#FIRST_GAMES}. */
  public static final int FIRST_GAMES_COUNT = 5;
  /** One pulse's length (ms); three run in ~1.5 s. */
  public static final int PULSE_MS = 500;
  public static final Color GOLD = new Color(0xd4af37), GOLD_EDGE = new Color(0xb8901f);

  private static volatile Mode mode = Mode.FIRST_GAMES;
  /** The clock (tests and pictures step it). */
  public static LongSupplier clock = System::currentTimeMillis;
  /** Where the games are counted (tests give their own node). */
  static Preferences prefs = Preferences.userRoot().node("ccue/promptAttention");

  public static Mode mode() { return mode; }
  public static void setMode(Mode m) { mode = m == null ? Mode.FIRST_GAMES : m; }

  /** A game of {@code module} began on this computer ({@code gameId}: the same game opened again is not counted twice). */
  public static void gameStarted(String module, String gameId) {
    try {
      String last = prefs.get(module + ".last", "");
      if (gameId != null && gameId.equals(last)) return;
      prefs.putInt(module + ".games", prefs.getInt(module + ".games", 0) + 1);
      if (gameId != null) prefs.put(module + ".last", gameId);
      prefs.flush();
    } catch (Exception ignored) { }
  }
  /** Games of {@code module} begun on this computer. */
  public static int games(String module) { try { return prefs.getInt(module + ".games", 0); } catch (Exception e) { return 0; } }
  /** How many pulses a new question gets now (0: the edge only turns gold; -1: nothing at all). */
  public static int pulses(String module) {
    switch (mode) {
      case NEVER: return -1;
      case ALWAYS: return GraphicsPower.light() ? 0 : 3;
      default: return GraphicsPower.light() ? 0 : games(module) <= FIRST_GAMES_COUNT ? 3 : 1;
    }
  }

  // ---------------------------------------------------------------- one strip

  private final JComponent strip;
  private final String module;
  private Object key;
  private long since;
  private int pulses;
  private final Timer timer;

  /** {@code strip}: the prompt strip, which calls {@link #paint} at the end of its own {@code paint}. */
  public PromptAttention(JComponent strip, String module) {
    this.strip = strip; this.module = module;
    timer = new Timer(40, e -> { strip.repaint(); if (!animating()) ((Timer) e.getSource()).stop(); });
  }

  /**
   * The game waits for this screen's answer to the question {@code key} (any value that differs from one question to the
   * next, e.g. the game's history length), or null when it does not. A new key starts the pulses; the same key again does
   * nothing; null clears the edge. Call it after the question is shown, never while dice or moves are still being shown.
   */
  public void waiting(Object key) {
    if (key == null) { if (this.key != null) { this.key = null; timer.stop(); strip.repaint(); } return; }
    if (key.equals(this.key)) return;
    this.key = key; since = clock.getAsLong(); pulses = pulses(module);
    if (pulses > 0) timer.restart();
    strip.repaint();
  }
  /** Is a question waiting (the edge shown)? */
  public boolean shown() { return key != null && pulses >= 0; }
  boolean animating() { return key != null && pulses > 0 && clock.getAsLong() - since < (long) pulses * PULSE_MS; }

  /** Paints the edge over the strip; call at the end of the strip's {@code paint(Graphics)}. */
  public void paint(Graphics g0) {
    if (!shown()) return;
    paintEdge(g0, strip.getWidth(), strip.getHeight(), glow());
  }
  /** The glow's strength now: rising and falling with each pulse, then a steady 0.35 while the question waits. */
  double glow() {
    long t = clock.getAsLong() - since;
    if (pulses <= 0 || t >= (long) pulses * PULSE_MS) return 0.35;
    return 0.35 + 0.65 * Math.abs(Math.sin(Math.PI * t / PULSE_MS));
  }

  /** The gold edge at strength {@code glow} (0..1) inside a {@code w} × {@code h} strip. */
  public static void paintEdge(Graphics g0, int w, int h, double glow) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (int i = 5; i >= 1; i--) {   // a soft glow, strongest at the edge, at most 5 px into the strip
      int a = (int) Math.round(glow * 255 * (6 - i) / 6.0 * 0.55);
      g.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), Math.max(0, Math.min(255, a))));
      g.setStroke(new BasicStroke(i * 2f));
      g.drawRect(i, i, w - 2 * i - 1, h - 2 * i - 1);
    }
    g.setColor(GOLD_EDGE); g.setStroke(new BasicStroke(2.5f)); g.drawRect(1, 1, w - 3, h - 3);
    g.dispose();
  }
}
