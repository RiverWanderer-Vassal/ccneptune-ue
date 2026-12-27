package ccue.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * A small label on a hex (standards "Flags on the battlefield", "Hex labels"; Mark, 1 Dec 2026: "those icon boxes could be
 * a bit neater too. the box is too small for the letters. Make them look nice like the dice icon boxes look nice"): the
 * look of CCN's dice labels, a warm parchment cell with a soft drop shadow, a brown edge and rounded corners, an icon
 * then bold text, sized round its contents so nothing touches the edge. Drawn in board units at any scale.
 * <p>{@code paint(g, cx, top, h, lead, text, tail)}: centred on cx, its top at top, h high; lead and tail are optional
 * images (a game's own art: the "May Ignore" mark, a counter) drawn square at 0.78 h. Returns the cell drawn.
 */
public final class HexLabel {
  private HexLabel() { }

  /** The cell's colours: fill, edge, text, shadow (CCN's dice labels by default); a game may set its own. */
  public static volatile Color FILL = new Color(0xf8c896), EDGE = new Color(0x8c5a2a), TEXT = new Color(0x2a1d0a), SHADOW = new Color(0, 0, 0, 100);

  /** The font for a label h high: bold, 0.62 h, as the dice labels. */
  public static Font font(double h) { return new Font("SansSerif", Font.BOLD, (int) Math.max(8, Math.round(h * 0.62))); }

  /** The width of a label h high with these contents. */
  public static double width(Graphics2D g, double h, Image lead, String text, Image tail) {
    double pad = h * 0.28, gap = h * 0.14, icon = h * 0.78, w = 2 * pad;
    int parts = 0;
    if (lead != null) { w += icon; parts++; }
    if (text != null && !text.isEmpty()) { w += g.getFontMetrics(font(h)).stringWidth(text); parts++; }
    if (tail != null) { w += icon; parts++; }
    return w + Math.max(0, parts - 1) * gap;
  }

  /** Paint the label; returns its cell (without the shadow). */
  public static Shape paint(Graphics2D g0, double cx, double top, double h, Image lead, String text, Image tail) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      Font f = font(h); g.setFont(f); FontMetrics fm = g.getFontMetrics();
      double w = width(g, h, lead, text, tail), x0 = cx - w / 2, arc = Math.max(6, h * 0.42);
      double pad = h * 0.28, gap = h * 0.14, icon = h * 0.78;
      RoundRectangle2D cell = new RoundRectangle2D.Double(x0, top, w, h, arc, arc);
      g.setColor(SHADOW); g.fill(new RoundRectangle2D.Double(x0 + h * 0.07, top + h * 0.1, w, h, arc, arc));
      g.setColor(FILL); g.fill(cell);
      g.setColor(EDGE); g.setStroke(new BasicStroke((float) Math.max(1.0, h * 0.05))); g.draw(cell);
      double x = x0 + pad, iy = top + (h - icon) / 2;
      if (lead != null) { draw(g, lead, x, iy, icon); x += icon + gap; }
      if (text != null && !text.isEmpty()) {
        g.setColor(TEXT);
        float base = (float) (top + (h + fm.getAscent() - fm.getDescent()) / 2.0);
        g.drawString(text, (float) x, base); x += fm.stringWidth(text) + gap;
      }
      if (tail != null) draw(g, tail, x, iy, icon);
      return cell;
    } finally { g.dispose(); }
  }

  static void draw(Graphics2D g, Image im, double x, double y, double s) {
    int iw = im.getWidth(null), ih = im.getHeight(null); if (iw <= 0 || ih <= 0) return;
    double k = Math.min(s / iw, s / ih), w = iw * k, hh = ih * k;
    g.drawImage(im, (int) Math.round(x + (s - w) / 2), (int) Math.round(y + (s - hh) / 2), (int) Math.round(w), (int) Math.round(hh), null);
  }
}
