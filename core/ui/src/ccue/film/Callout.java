package ccue.film;

import java.awt.*;
import java.awt.geom.*;
import java.util.List;

/** A moment a film calls out over the battlefield in a titled box ("Cannot retreat!", "Leader lost!", "A lucky roll!"):
 *  its title, the line that tells it, whether it is bad news (red) or not (gold), the game's key for it, and whether it
 *  comes once the dice have settled (core "Callouts follow the dice") or as it happens. Its look is a style choice:
 *  {@link Look#NOTICE}, a period notice (aged paper, a double ruled frame, CCN's), or {@link Look#CARD}, a cream card
 *  (CCN before 0.1.298). The line says what came of it, in the game's theme, never a tally of hits, dice or odds
 *  (core standard "A film popup says the outcome and its theme, never the dice", Mark 3 Dec 2026). */
public final class Callout {
  public enum Look { NOTICE, CARD }
  public enum Tone { RED, GOLD }
  public final String title, line, key; public final Tone tone; public final boolean after;
  /** A sound heard as it comes up (the game's sound name), or null; and how long it is let run. */
  public final String sound; public final long soundMs;
  public Callout(String title, String line, Tone tone, String key, boolean after, String sound, long soundMs) {
    this.title = title; this.line = line; this.tone = tone; this.key = key; this.after = after; this.sound = sound; this.soundMs = soundMs;
  }
  public static final Color RED = new Color(0x9a1f16), GOLD = new Color(0xd9a520), INK = new Color(0x2b2418);

  /** The box's size for this callout: {width, height}; the line wraps within {@code maxW} (never cut). */
  public int[] size(Graphics2D g, Font hf, Font bf, double u, int maxW, Look look) {
    FontMetrics hm = g.getFontMetrics(hf), bm = g.getFontMetrics(bf);
    int pad = pad(u, look); List<String> lines = FilmText.wrap(line, bm, maxW - 2 * pad);
    int tw = hm.stringWidth(title); for (String l : lines) tw = Math.max(tw, bm.stringWidth(l));
    return new int[] { Math.min(maxW, tw + 2 * pad), 2 * pad + hm.getHeight() + gap(u, look) + lines.size() * bm.getHeight() };
  }
  static int pad(double u, Look look) { return (int) Math.round((look == Look.NOTICE ? 24 : 18) * u); }
  static int gap(double u, Look look) { return (int) Math.round((look == Look.NOTICE ? 10 : 4) * u); }

  /** Draws the box at (x, y), {@code alpha} faded and {@code scale} grown from its top centre (the pop as it comes up). */
  public void paint(Graphics2D gr, Font hf, Font bf, double u, int x, int y, int boxW, int boxH, Look look, double alpha, double scale) {
    FontMetrics hm = gr.getFontMetrics(hf), bm = gr.getFontMetrics(bf);
    int pad = pad(u, look), gap = gap(u, look);
    List<String> lines = FilmText.wrap(line, bm, boxW - 2 * pad);
    boolean red = tone == Tone.RED; Color edge = red ? RED : GOLD;
    Graphics2D g2 = (Graphics2D) gr.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, alpha))));
    g2.translate(x + boxW / 2.0, y); g2.scale(scale, scale); g2.translate(-(x + boxW / 2.0), -y);
    Color frame = red ? edge : new Color(0x5a4214);
    if (look == Look.NOTICE) {   // aged paper under a double ruled frame, its corners marked
      double in = 6 * u, d = 5 * u;
      g2.setColor(new Color(0, 0, 0, 120)); g2.fillRect(x + (int) (5 * u), y + (int) (7 * u), boxW, boxH);
      g2.setPaint(new GradientPaint(x, y, new Color(0xf8efd4), x, y + boxH, new Color(0xe6d3a4))); g2.fillRect(x, y, boxW, boxH);
      g2.setPaint(new RadialGradientPaint(new Point2D.Double(x + boxW / 2.0, y + boxH / 2.0), (float) Math.max(boxW, boxH) * 0.75f,
          new float[] { 0.55f, 1f }, new Color[] { new Color(0x8a6a30, true), new Color(0x548a6a30, true) }));
      g2.fillRect(x, y, boxW, boxH);   // the paper browned towards its edges
      g2.setColor(frame); g2.setStroke(new BasicStroke((float) (3.2 * u))); g2.drawRect(x, y, boxW, boxH);
      g2.setStroke(new BasicStroke((float) (1.2 * u))); g2.draw(new Rectangle2D.Double(x + in, y + in, boxW - 2 * in, boxH - 2 * in));
      for (double[] c : new double[][] { { x + in, y + in }, { x + boxW - in, y + in }, { x + in, y + boxH - in }, { x + boxW - in, y + boxH - in } }) g2.fill(lozenge(c[0], c[1], d));
    } else {
      int arc = (int) Math.round(18 * u);
      g2.setColor(new Color(0, 0, 0, 120)); g2.fillRoundRect(x + (int) (4 * u), y + (int) (6 * u), boxW, boxH, arc, arc);
      g2.setColor(new Color(0xfbf5e3)); g2.fillRoundRect(x, y, boxW, boxH, arc, arc);
      g2.setColor(edge); g2.setStroke(new BasicStroke((float) (3.5 * u))); g2.drawRoundRect(x, y, boxW, boxH, arc, arc);
    }
    g2.setFont(hf); g2.setColor(red ? edge : new Color(0x7a5a10));
    g2.drawString(title, x + (boxW - hm.stringWidth(title)) / 2, y + pad + hm.getAscent());
    if (look == Look.NOTICE) {   // a rule under the title, a lozenge at its middle
      double d = 5 * u, ry = y + pad + hm.getHeight() + u, half = Math.min(boxW * 0.3, hm.stringWidth(title) * 0.6);
      g2.setColor(frame); g2.setStroke(new BasicStroke((float) (1.2 * u)));
      g2.draw(new Line2D.Double(x + boxW / 2.0 - half, ry, x + boxW / 2.0 - 2 * d, ry));
      g2.draw(new Line2D.Double(x + boxW / 2.0 + 2 * d, ry, x + boxW / 2.0 + half, ry));
      g2.fill(lozenge(x + boxW / 2.0, ry, d));
    }
    g2.setFont(bf); g2.setColor(INK);
    int ly = y + pad + hm.getHeight() + gap + bm.getAscent();
    for (String l : lines) { g2.drawString(l, x + (boxW - bm.stringWidth(l)) / 2, ly); ly += bm.getHeight(); }
    g2.dispose();
  }
  public static Shape lozenge(double cx, double cy, double d) {
    Path2D.Double p = new Path2D.Double(); p.moveTo(cx, cy - d); p.lineTo(cx + d, cy); p.lineTo(cx, cy + d); p.lineTo(cx - d, cy); p.closePath(); return p;
  }

  /** Where a box goes so it covers none of what must stay seen (core: no caption, headline or callout covers the dice or
   *  a unit in the fight): the intended spot, else the top, foot or middle of {@code area}, centred or at a side, the
   *  first that covers nothing in {@code keep} and misses {@code avoid}; failing that, the one that covers least. */
  public static int[] clearSpot(Rectangle area, int margin, int boxW, int boxH, int x0, int y0, List<? extends Rectangle2D> keep, Rectangle2D avoid) {
    int top = area.y + margin, foot = area.y + area.height - margin - boxH, mid = area.y + (area.height - boxH) / 2;
    int cx = area.x + (area.width - boxW) / 2, lx = area.x + margin, rx = area.x + area.width - margin - boxW;
    int[][] spots = { { x0, y0 }, { cx, top }, { cx, foot }, { cx, mid }, { lx, top }, { rx, top }, { lx, foot }, { rx, foot }, { lx, mid }, { rx, mid } };
    int[] best = spots[0]; double least = Double.MAX_VALUE;
    for (int[] s : spots) {
      if (s[1] < area.y || s[1] + boxH > area.y + area.height) continue;
      Rectangle2D r = new Rectangle2D.Double(s[0], s[1], boxW, boxH);
      double cover = avoid != null && r.intersects(avoid) ? 1e12 : 0;
      if (keep != null) for (Rectangle2D k : keep) if (r.intersects(k)) { Rectangle2D i = r.createIntersection(k); cover += i.getWidth() * i.getHeight(); }
      if (cover == 0) return s;
      if (cover < least) { least = cover; best = s; }
    }
    return best;
  }
}
