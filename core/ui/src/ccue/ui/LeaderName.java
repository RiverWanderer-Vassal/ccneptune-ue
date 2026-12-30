package ccue.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.RoundRectangle2D;

/** A Leader's name on a plate of its own, so it reads the same over any terrain, piece or dice (Mark, 30 Dec 2026,
 *  19:24: "How will we ensure the leader label is readable against a variety of backgrounds ? you may use special
 *  labels (e.g. white text on blue) for pre-game labels. Leader name labels in game are off by default, with an option
 *  to have them on."). In game (the "Leader names" option, off by default): a cream plate with a thin dark edge and
 *  dark text. Pre-game pictures (browser, scenario sheet, set-up): a plate in the army's colour with white text (dark
 *  text when the colour is light). The plate stands centred just above the Leader's own piece, never over a piece;
 *  a Leader shown as a standard keeps his name to the side of the medal ({@link LeaderMark#name}). */
public final class LeaderName {
  private LeaderName() {}
  /** The name's letters, mm high (capitals), and the plate's padding and corner radius, mm. */
  public static final double TEXT_MM = 2.6, PAD_X_MM = 1.2, PAD_Y_MM = 0.6, RADIUS_MM = 1.0, ABOVE_MM = 1.0;
  /** The plate never impinges on other pieces (Mark, 30 Dec 2026, 19:56: "those leader label are too big. they should
   *  not impinge on other pieces"): it stays at real scale (v0.199.1's growth when zoomed out is gone) and, given the
   *  room it may use (the Leader's own hex above his piece), shrinks to fit it, down to MIN_SHARE of its size, and
   *  slides sideways to stay inside. */
  public static final double MIN_SHARE = 0.6;
  /** @deprecated v0.199.2: no longer used; the plate stays at real scale. */
  @Deprecated public static final double MIN_TEXT_PX = 0;
  public static final Color GAME_FILL = new Color(250, 244, 226), GAME_EDGE = new Color(60, 45, 25), GAME_INK = new Color(35, 25, 10);
  /** The plate's bounds for a name centred at cx with its bottom ABOVE_MM above pieceTop (board units). */
  public static Rectangle.Double bounds(Graphics2D g, String text, double cx, double pieceTop, double unitsPerMm) {
    TextLayout tl = layout(g, text, unitsPerMm);
    double w = tl.getBounds().getWidth() + 2 * PAD_X_MM * unitsPerMm, h = (tl.getAscent() + tl.getDescent()) * 0.78 + 2 * PAD_Y_MM * unitsPerMm;
    return new Rectangle.Double(cx - w / 2, pieceTop - ABOVE_MM * unitsPerMm - h, w, h);
  }
  /** Draws the plate centred over a piece whose top is at pieceTop. army null = the in-game cream plate; else the
   *  pre-game plate in that colour. */
  public static Rectangle.Double plate(Graphics2D g0, String text, double cx, double pieceTop, double unitsPerMm, Color army) {
    return plate(g0, text, cx, pieceTop, unitsPerMm, army, null);
  }
  /** As {@link #plate(Graphics2D, String, double, double, double, Color)}, kept inside room (board units; null: anywhere):
   *  smaller, down to MIN_SHARE, then moved sideways, until it fits; at the smallest it is drawn as near inside as it
   *  gets. Games pass the Leader's own hex. */
  public static Rectangle.Double plate(Graphics2D g0, String text, double cx, double pieceTop, double unitsPerMm, Color army, Shape room) {
    if (text == null || text.isEmpty()) return null;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    Rectangle.Double b = bounds(g, text, cx, pieceTop, unitsPerMm);
    if (room != null) {
      double base = unitsPerMm, x0 = cx;
      search:
      for (double f = 1; f >= MIN_SHARE - 1e-9; f -= 0.05) {
        unitsPerMm = base * f;
        for (double dx : new double[] { 0, -1, 1, -2, 2, -3, 3, -4, 4, -6, 6 }) {
          cx = x0 + dx * base; b = bounds(g, text, cx, pieceTop, unitsPerMm);
          if (room.contains(b)) break search;
        }
        cx = x0; b = bounds(g, text, cx, pieceTop, unitsPerMm);
      }
    }
    double r = RADIUS_MM * unitsPerMm;
    RoundRectangle2D.Double box = new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 2 * r, 2 * r);
    g.setColor(new Color(0, 0, 0, 70)); g.fill(new RoundRectangle2D.Double(b.x + 0.3 * unitsPerMm, b.y + 0.4 * unitsPerMm, b.width, b.height, 2 * r, 2 * r));
    Color fill = army == null ? GAME_FILL : army, edge = army == null ? GAME_EDGE : Color.WHITE, ink = army == null ? GAME_INK : inkOn(army);
    g.setColor(fill); g.fill(box);
    g.setColor(edge); g.setStroke(new BasicStroke((float) Math.max(1, 0.3 * unitsPerMm))); g.draw(box);
    TextLayout tl = layout(g, text, unitsPerMm);
    Rectangle bb = tl.getBounds().getBounds();
    g.setColor(ink);
    tl.draw(g, (float) (cx - tl.getBounds().getCenterX()), (float) (b.y + b.height / 2 - tl.getBounds().getCenterY()));
    g.dispose();
    return b;
  }
  /** White on a dark army colour, dark on a light one (Spanish yellow, Austrian white). */
  public static Color inkOn(Color c) {
    double l = 0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue();
    return l > 150 ? GAME_INK : Color.WHITE;
  }
  static TextLayout layout(Graphics2D g, String text, double unitsPerMm) {
    Font f = new Font("Serif", Font.BOLD, 100);
    TextLayout probe = new TextLayout("H", f, g.getFontRenderContext());
    float size = (float) (100 * TEXT_MM * unitsPerMm / Math.max(1, probe.getBounds().getHeight()));
    return new TextLayout(text, f.deriveFont(size), g.getFontRenderContext());
  }
}
