package ccue.ui;

import java.awt.*;
import java.awt.geom.*;

/**
 * The section icon of the Epic cards, for the buttons that play a card from the hand (core standard "Playing a card from
 * the hand": icons, never words; Mark, 30 Nov 2026, CCN Epic Friedland [t12.2.383]: "allow that to be selected as the card
 * is played - e.g. the method used for CCA Epic (This should be a CORE STANDARD!!!!)"). Three blocks with an arrow on
 * each, Left, Center and Right as the player sees them; the sections the play orders dark, the others pale. Drawn to any
 * size. Lifted from CCA's {@code GamePanel.paintPlayIcon}.
 */
public final class SectionIcon {
  private SectionIcon() {}
  public static final Color ON = new Color(0x2a1d0a), PALE = new Color(0xc9b98f);
  public static final Color FACE = new Color(0xf3e6c4), EDGE = new Color(0x8c6a2a);

  /**
   * Draws the icon centred in {@code b}. {@code lit}: the sections ordered, any of "L", "C", "R" (e.g. "LC"); {@code bar}:
   * a bar over all three (an Army play).
   */
  public static void paint(Graphics2D g0, Rectangle b, String lit, boolean bar, Color on, Color pale) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    double u = Math.min(b.width / 36.0, b.height / 20.0);   // the icon's unit: 36 x 20 at scale 1
    double iw = 30 * u, x0 = b.x + (b.width - iw) / 2, base = b.y + b.height / 2.0 + 7 * u;
    for (int i = 0; i < 3; i++) {
      boolean l = lit != null && lit.indexOf("LCR".charAt(i)) >= 0;
      double cx = x0 + i * 11 * u + 4 * u;
      g.setColor(l ? on : pale);
      g.fill(new Rectangle2D.Double(cx - 4 * u, base - 3 * u, 8 * u, 3 * u));   // the block
      Path2D a = new Path2D.Double();   // the arrow on it
      a.moveTo(cx - 4.5 * u, base - 8.5 * u); a.lineTo(cx, base - 13 * u); a.lineTo(cx + 4.5 * u, base - 8.5 * u);
      a.lineTo(cx + 1.3 * u, base - 8.5 * u); a.lineTo(cx + 1.3 * u, base - 4 * u); a.lineTo(cx - 1.3 * u, base - 4 * u); a.lineTo(cx - 1.3 * u, base - 8.5 * u);
      a.closePath(); g.fill(a);
    }
    if (bar) { g.setColor(on); g.fill(new Rectangle2D.Double(x0 - u, base - 16 * u, iw + 2 * u, 2 * u)); }
    g.dispose();
  }

  /** A play button's face: parchment, brown edge, the icon; {@code grey}: it would order nothing somewhere (still readable);
   *  {@code hover}: pointed at. */
  public static void button(Graphics2D g0, Rectangle b, String lit, boolean bar, boolean grey, boolean hover) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    RoundRectangle2D r = new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 8, 8);
    g.setColor(new Color(0, 0, 0, 110)); g.fill(new RoundRectangle2D.Double(b.x + 1, b.y + 2, b.width, b.height, 8, 8));
    g.setColor(hover ? new Color(0xfff6dc) : FACE); g.fill(r);
    g.setColor(hover ? new Color(0xd4af37) : EDGE); g.setStroke(new BasicStroke(hover ? 2.2f : 1.4f)); g.draw(r);
    paint(g, new Rectangle(b.x + 2, b.y + 2, b.width - 4, b.height - 4), lit, bar, grey ? new Color(0x7a6a4a) : ON, PALE);
    g.dispose();
  }
}
