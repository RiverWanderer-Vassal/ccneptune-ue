package ccue.ui;

import java.awt.*;
import java.awt.geom.*;

/**
 * The movement signs (Mark, 20 Nov 2026: "Core - pick up on the stop / no battle iconography. Implementation in 5.2 is
 * the model"; CCN 5.2 took them from the CCN VASSAL module v5): while an ordered unit is picked, each hex it may reach
 * shows, at its upper right, clear of a unit standing there:
 * <ul>
 * <li>a <b>Stop</b> sign (a red octagon with a white hand) where the terrain stops its movement;</li>
 * <li>a <b>No Battle</b> sign (a blue disc with a black ring and a bar) where it could not battle after moving there;</li>
 * <li>both, the Stop sign in front and the disc behind it to the upper right, where both are true.</li>
 * </ul>
 * Drawn here as shapes, so they are sharp at every zoom and need no art. Which hexes stop a unit or bar its battle is the
 * game's rules: the game works them out and calls {@link #paint} for each reachable hex (docs/standards.md, "Movement
 * signs"). No game types.
 */
public final class MoveSigns {
  private MoveSigns() { }
  static final Color RED = new Color(0xd0, 0x10, 0x10), RIM = new Color(0xf4, 0xc4, 0xc4), DARK = new Color(0x8a, 0x00, 0x00),
      BLUE = new Color(33, 150, 243);

  /**
   * The signs for one hex: centre (cx, cy), hex radius r (centre to corner), in the battlefield's own coordinates. Nothing
   * when neither is true.
   */
  public static void paint(Graphics2D g0, double cx, double cy, double r, boolean stop, boolean noBattle) {
    if (!stop && !noBattle) return;
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      double sz = r * 0.46, x = cx + r * 0.30, y = cy - r * 0.78;   // where CCN 5.2 puts them (v5's markers, 25 px at 55 px hexes)
      if (stop && noBattle) {   // v5's Stop and No Battle marker: the disc behind, up and to the right; the Stop sign in front
        double u = sz / 25.0;
        noBattle(g, x + 11 * u, y, 24 * u);
        stop(g, x, y + 9 * u, sz);
      } else if (stop) stop(g, x, y, sz);
      else noBattle(g, x, y, sz);
    } finally { g.dispose(); }
  }

  /** The Stop sign in a box sz wide at (x, y): a red octagon with a pale rim and a white raised hand. */
  public static void stop(Graphics2D g, double x, double y, double sz) {
    Path2D oct = octagon(x + sz / 2, y + sz / 2, sz / 2);
    g.setColor(RIM); g.fill(oct);
    Path2D in = octagon(x + sz / 2, y + sz / 2, sz / 2 * 0.84);
    g.setColor(RED); g.fill(in);
    g.setColor(DARK); g.setStroke(new BasicStroke((float) Math.max(0.6, sz * 0.03))); g.draw(in);
    hand(g, x, y, sz);
  }

  /** The No Battle sign in a box sz wide at (x, y): a blue disc, a black ring, a bar from lower left to upper right. */
  public static void noBattle(Graphics2D g, double x, double y, double sz) {
    Ellipse2D e = new Ellipse2D.Double(x, y, sz, sz);
    g.setColor(BLUE); g.fill(e);
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) Math.max(1.5, sz * 0.09))); g.draw(e);
    g.setStroke(new BasicStroke((float) Math.max(2, sz * 0.14), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x + sz * 0.27, y + sz * 0.73, x + sz * 0.73, y + sz * 0.27));
  }

  /** A regular octagon of circumradius rad about (cx, cy), flat at the top as a stop sign. */
  static Path2D octagon(double cx, double cy, double rad) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < 8; i++) {
      double a = Math.toRadians(22.5 + 45 * i), px = cx + rad * Math.cos(a), py = cy + rad * Math.sin(a);
      if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
    }
    p.closePath();
    return p;
  }

  /** The raised right hand, palm out (v5's): four fingers, the thumb out to the right, the palm; white. */
  static void hand(Graphics2D g, double x, double y, double sz) {
    double u = sz / 25.0;
    Area a = new Area(new RoundRectangle2D.Double(x + 7.6 * u, y + 10.5 * u, 9.6 * u, 9.6 * u, 4.5 * u, 4.5 * u));   // palm
    double[][] f = { { 7.6, 6.6, 9.0 }, { 10.1, 5.2, 10.4 }, { 12.6, 5.6, 10.0 }, { 15.1, 7.0, 8.6 } };   // fingers: left, top, length
    for (double[] k : f) a.add(new Area(new RoundRectangle2D.Double(x + k[0] * u, y + k[1] * u, 2.1 * u, k[2] * u, 2.1 * u, 2.1 * u)));
    Shape thumb = new RoundRectangle2D.Double(-1.2 * u, -7.0 * u, 2.4 * u, 8.2 * u, 2.4 * u, 2.4 * u);   // up from its root
    AffineTransform t = AffineTransform.getTranslateInstance(x + 16.0 * u, y + 17.8 * u); t.rotate(Math.toRadians(42));
    a.add(new Area(t.createTransformedShape(thumb)));
    g.setColor(Color.WHITE); g.fill(a);
  }
}
