package ccue.ui;

import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Locale;

/**
 * Army names on the board's edges (core standard "Army names on the board's edges"; from CCM UE's side bands, which
 * Mark liked in his first Medieval game, 29 Dec 2026: "the board edge labels are nice"). Each side's edge, the one its
 * army's baseline borders, carries the army's colour and its name, so who is where reads at a glance, flipped or not.
 *
 * {@link #band} is Medieval's look: a full-width band in the army's colour with the name in capitals in the middle.
 * {@link #plate} is the same name on a small plate in the army's colour, for an edge that already holds something
 * (Napoleonics' Victory Banners along the edge). Core v0.127.0.
 */
public final class EdgeBands {
  private EdgeBands() {}
  /** The name's colour on the band. */
  public static final Color TEXT = new Color(255, 255, 255, 235);

  /** A band filling r in the side's colour, its name in capitals centred (Serif bold, about two thirds of r's height). */
  public static void band(Graphics2D g0, Rectangle2D r, String name, Color side) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(side); g.fill(r);
      if (name == null || name.isEmpty()) return;
      String t = name.toUpperCase(Locale.ROOT);
      Font f = new Font("Serif", Font.BOLD, Math.max(9, (int) Math.round(r.getHeight() * 0.68)));
      g.setFont(f);
      FontMetrics fm = g.getFontMetrics();
      for (float pt = f.getSize2D(); pt > 8 && fm.stringWidth(t) > r.getWidth() - 8; pt -= 0.5f) { g.setFont(f.deriveFont(pt)); fm = g.getFontMetrics(); }
      g.setColor(TEXT);
      g.drawString(t, (float) (r.getCenterX() - fm.stringWidth(t) / 2.0), (float) (r.getCenterY() + (fm.getAscent() - fm.getDescent()) / 2.0));
    } finally { g.dispose(); }
  }

  /**
   * The name on a rounded plate in the side's colour, h tall, its left edge at x (or its right edge, when alignRight),
   * centred on y. Returns the plate's bounds (for a hover or to keep other things clear of it).
   */
  public static Rectangle2D plate(Graphics2D g0, double x, double y, double h, String name, Color side, boolean alignRight) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      String t = name == null ? "" : name.toUpperCase(Locale.ROOT);
      g.setFont(new Font("Serif", Font.BOLD, Math.max(9, (int) Math.round(h * 0.66))));
      FontMetrics fm = g.getFontMetrics();
      double w = fm.stringWidth(t) + h * 0.9, left = alignRight ? x - w : x;
      RoundRectangle2D p = new RoundRectangle2D.Double(left, y - h / 2, w, h, h * 0.5, h * 0.5);
      g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(left + 1, y - h / 2 + 2, w, h, h * 0.5, h * 0.5));
      g.setColor(side); g.fill(p);
      g.setColor(new Color(255, 255, 255, 90)); g.setStroke(new BasicStroke(1f)); g.draw(p);
      g.setColor(TEXT);
      g.drawString(t, (float) (left + (w - fm.stringWidth(t)) / 2), (float) (y + (fm.getAscent() - fm.getDescent()) / 2.0));
      return p.getBounds2D();
    } finally { g.dispose(); }
  }
}
