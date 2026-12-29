package ccue.ui;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Flares (core standard "Flares"; CCN UE, Mark, 17 Nov 2026: "as VASSAL's flare"; for every module from the 29 Dec
 * 2026 review): Alt / Option + click on a hex (released where it was pressed; a drag pans) shows three red rings
 * pulsing out from it for a few seconds, with the sender's name above, on this board at once and on every other
 * player's board online (the game sends its own never-logged command). H is the game's hex type; the times come from
 * the board's clock (the film clock in a film).
 */
public final class Flares<H> {
  /** How long a flare shows. */
  public static final int MS = 2600;
  private final List<Object[]> live = new ArrayList<>();   // {hex, who, when}

  public void add(H hex, String who, long now) { if (hex != null) live.add(new Object[] { hex, who, now }); }
  /** Drops the flares that are over; true while any is left. */
  public boolean prune(long now) { live.removeIf(f -> now - (Long) f[2] > MS); return !live.isEmpty(); }
  public boolean isEmpty() { return live.isEmpty(); }
  public void clear() { live.clear(); }

  /** Paints every flare: R is the hex's radius in the units of centre(). */
  @SuppressWarnings("unchecked")
  public void paint(Graphics2D g, Function<H, Point2D> centre, double R, long now) {
    for (Object[] f : live) {
      double t = (now - (Long) f[2]) / (double) MS; Point2D c = centre.apply((H) f[0]);
      Stroke was = g.getStroke();
      for (int k = 0; k < 3; k++) {   // three rings, one after another, growing and fading
        double ph = (t * 3 - k * 0.35) % 1.0; if (ph < 0) continue;
        double rr = R * (0.35 + 0.9 * ph); int a = (int) (230 * (1 - ph) * Math.min(1, (1 - t) * 4));
        g.setStroke(new BasicStroke((float) (R * 0.09))); g.setColor(new Color(235, 30, 30, Math.max(0, a)));
        g.draw(new Ellipse2D.Double(c.getX() - rr, c.getY() - rr, rr * 2, rr * 2));
      }
      g.setStroke(was);
      String who = (String) f[1];
      if (who != null && !who.isEmpty()) {
        Font f0 = g.getFont(); g.setFont(f0.deriveFont(Font.BOLD, (float) (R * 0.34)));
        FontMetrics fm = g.getFontMetrics(); int w = fm.stringWidth(who);
        float x = (float) (c.getX() - w / 2.0), y = (float) (c.getY() - R * 1.05);
        g.setColor(new Color(0, 0, 0, 150)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x - 6, y - fm.getAscent(), w + 12, fm.getHeight(), 8, 8));
        g.setColor(Color.WHITE); g.drawString(who, x, y - fm.getDescent() + 2); g.setFont(f0);
      }
    }
  }
}
