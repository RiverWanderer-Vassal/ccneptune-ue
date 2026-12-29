package ccue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.JLabel;

/**
 * The two phases of a tour step about a watercourse and its exceptions (Mark, 10 Nov 2026), shared by the game's tour
 * and the scenario chooser's preview so both follow the same script: first the named watercourse lit with the rule;
 * after {@link #PHASE1_MS} (or at Next) its exceptions (fords, bridges) flash in their own colour and their legend (and
 * any second part of the rule) slides in, the watercourse staying lit. The timer runs only while a step animates; with
 * animation off the second phase shows settled at once. Game-free (from CCN UE, core v0.154.0): the game gives whether
 * animation is on and its clock (the film clock while a video is made).
 */
public final class TourPhases {
  public static final int PHASE1_MS = 1500, REVEAL_MS = 450, FLASH_MS = 1200;
  private int phase = 2; private long at; private String key;
  /** Headless shots: a fixed clock. */
  public Long clock;
  private final Runnable repaint;
  private final javax.swing.Timer timer;
  private final java.util.function.BooleanSupplier animate;
  private final java.util.function.LongSupplier wall;
  /** repaint: what to redraw as the phases move on; animate: whether animation is on now; wall: the game's clock. */
  public TourPhases(Runnable repaint, java.util.function.BooleanSupplier animate, java.util.function.LongSupplier wall) {
    this.repaint = repaint; this.animate = animate == null ? () -> true : animate; this.wall = wall == null ? System::currentTimeMillis : wall;
    timer = new javax.swing.Timer(35, e -> tick());
  }

  public long now() { return clock != null ? clock : wall.getAsLong(); }
  public int phase() { return phase; }
  /** Milliseconds since the second phase began (-1 in the first; very large once settled). */
  public long ms() { return phase < 2 ? -1 : at == 0 ? Long.MAX_VALUE / 4 : now() - at; }
  /** How far the second part of the text has come in, 0 to 1. */
  public float reveal() { if (phase < 2) return 0; long t = ms(); return t >= REVEAL_MS ? 1f : t / (float) REVEAL_MS; }
  /** How strongly the exceptions flash now, 0 to 1 (three pulses). */
  public double pulse() { long t = ms(); return phase < 2 || t >= FLASH_MS ? 0 : Math.pow(Math.sin(Math.PI * t * 3.0 / FLASH_MS), 2); }

  /** A step shown (each refresh): a new one starts its first phase if it has two and animation is on, else settles. */
  public void show(String stepKey, boolean twoPhase) {
    if (stepKey.equals(key)) return;
    key = stepKey;
    if (twoPhase && animate.getAsBoolean()) { phase = 1; at = now(); timer.start(); }
    else { phase = 2; at = 0; timer.stop(); }
  }
  public void toPhase2() {
    phase = 2; at = animate.getAsBoolean() ? now() : 0;
    if (at == 0) timer.stop(); else timer.start();
    repaint.run();
  }
  public void stop() { key = null; phase = 2; at = 0; timer.stop(); }
  private void tick() {
    if (phase == 1 && now() - at >= PHASE1_MS) { toPhase2(); return; }
    if (phase >= 2 && ms() > Math.max(FLASH_MS, REVEAL_MS)) timer.stop();
    repaint.run();
  }

  /** A label whose text below {@link #splitY} (the second phase's) is laid out from the start, so its size never
   *  changes, but hidden in the first phase; in the second it rises into place as it fades in. */
  public static final class RevealLabel extends JLabel {
    public TourPhases phases; public int splitY = -1;
    /** Where the second part (the html {@code part}, as set in the text) begins: the height of the text without it. */
    public void split(String part) {
      if (part == null || part.isEmpty()) { splitY = -1; return; }
      JLabel m = new JLabel(getText().replace(part, "")); m.setFont(getFont());
      splitY = m.getPreferredSize().height;
    }
    @Override protected void paintComponent(Graphics g0) {
      if (splitY < 0 || phases == null) { super.paintComponent(g0); return; }
      float a = phases.reveal();
      if (a >= 1) { super.paintComponent(g0); return; }
      int w = getWidth(), h = getHeight(), y = Math.max(0, (h - getPreferredSize().height) / 2) + splitY;
      Graphics2D g = (Graphics2D) g0.create(); g.clipRect(0, 0, w, y); super.paintComponent(g); g.dispose();
      if (a <= 0 || w <= 0 || h <= y) return;
      // the second part alone, drawn lower and fainter, rising into place
      BufferedImage im = new BufferedImage(w, h - y, BufferedImage.TYPE_INT_ARGB);
      Graphics2D gi = im.createGraphics(); gi.translate(0, -y); gi.setClip(0, y, w, h - y);
      gi.setRenderingHints(((Graphics2D) g0).getRenderingHints()); super.paintComponent(gi); gi.dispose();
      g = (Graphics2D) g0.create(); g.clipRect(0, y, w, h - y);
      g.setComposite(AlphaComposite.SrcOver.derive(a)); g.drawImage(im, 0, y + Math.round((1 - a) * 18), null); g.dispose();
    }
  }
}
