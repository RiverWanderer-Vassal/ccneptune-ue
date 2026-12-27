package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Small markers on the battlefield (objective banners, held or greyed) stand off whatever lies under them (core standard
 * "Markers stand off highlights"; Mark, 1 Dec 2026: the greyed, unheld objective banner was hard to see over the blue
 * highlight; "The core standard probably needs to allow for the general colour of base game board and tiles").
 * <ul>
 * <li>{@link #outlined}: the marker with a thin dark outline that follows its shape and a soft shadow below it.</li>
 * <li>{@link #ring}: a highlight on a hex that carries a marker is drawn as a ring along the hex's edge, not a fill, so
 *     the hex's middle (where the marker stands) keeps the board's own colour.</li>
 * </ul>
 * The colours come from each game's board and tile palette: {@link Palette}, set once by the game.
 */
public final class MarkerContrast {
  private MarkerContrast() {}

  /** A game's colours for marker edges and shadows, chosen against its board and tiles. */
  public static final class Palette {
    public final Color edge, shadow;
    public Palette(Color edge, Color shadow) { this.edge = edge; this.shadow = shadow; }
  }
  /** The default: a dark brown edge and a soft black shadow, for a light green or tan board (CCN). A game on a yellow or
   *  sand board (CCA's yellowy hex edges) sets its own. */
  public static volatile Palette palette = new Palette(new Color(0x2a1d0a), new Color(0, 0, 0, 90));

  static final Map<BufferedImage, BufferedImage> CACHE = new WeakHashMap<>();

  /**
   * The marker with a thin outline following its opaque pixels (about 1/24 of its width, at least 1 px) and a soft shadow
   * offset below it, in a slightly larger image; draw it with {@link #draw} so the marker itself stays where it was.
   */
  public static synchronized BufferedImage outlined(BufferedImage src) {
    if (src == null) return null;
    return CACHE.computeIfAbsent(src, MarkerContrast::make);
  }
  /** The margin {@link #outlined} adds on each side, in the source image's pixels. */
  public static int margin(BufferedImage src) { return Math.max(2, Math.round(src.getWidth() / 24f)) + 3; }

  static BufferedImage make(BufferedImage src) {
    int w = src.getWidth(), h = src.getHeight(), t = Math.max(1, Math.round(w / 24f)), m = margin(src);
    BufferedImage out = new BufferedImage(w + 2 * m, h + 2 * m, BufferedImage.TYPE_INT_ARGB);
    int[] a = new int[w * h];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) a[y * w + x] = src.getRGB(x, y) >>> 24;
    Palette p = palette;
    // the shadow: the shape, offset down a little and blurred by a few spread copies
    int sh = p.shadow.getAlpha(), off = Math.max(1, t);
    for (int y = -2; y < h + 2; y++) for (int x = -2; x < w + 2; x++) {
      int s = 0, n = 0;
      for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) { int sx = x + dx, sy = y + dy - off; n++; if (sx >= 0 && sy >= 0 && sx < w && sy < h) s += a[sy * w + sx]; }
      int al = s * sh / (n * 255);
      if (al > 0) out.setRGB(x + m, y + m, (al << 24) | (p.shadow.getRGB() & 0xffffff));
    }
    // the outline: every transparent pixel within t of an opaque one
    int edge = p.edge.getRGB() & 0xffffff;
    for (int y = -t; y < h + t; y++) for (int x = -t; x < w + t; x++) {
      int here = x >= 0 && y >= 0 && x < w && y < h ? a[y * w + x] : 0, best = 0;
      if (here > 200) continue;
      for (int dy = -t; dy <= t; dy++) for (int dx = -t; dx <= t; dx++) {
        int sx = x + dx, sy = y + dy; if (sx < 0 || sy < 0 || sx >= w || sy >= h) continue;
        if (dx * dx + dy * dy <= t * t + 1) best = Math.max(best, a[sy * w + sx]);
      }
      if (best > 60) out.setRGB(x + m, y + m, (Math.min(230, best) << 24) | edge);
    }
    Graphics2D g = out.createGraphics(); g.drawImage(src, m, m, null); g.dispose();
    return out;
  }

  /** Draws {@code src} outlined into {@code r} (the rectangle the plain marker would fill). */
  public static void draw(Graphics2D g, BufferedImage src, Rectangle2D r) {
    BufferedImage o = outlined(src); if (o == null) return;
    double m = margin(src), sx = r.getWidth() / src.getWidth(), sy = r.getHeight() / src.getHeight();
    Object q = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(o, (int) Math.round(r.getX() - m * sx), (int) Math.round(r.getY() - m * sy), (int) Math.round(o.getWidth() * sx), (int) Math.round(o.getHeight() * sy), null);
    if (q != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, q);
  }

  /** A highlight on a hex with a marker: a ring inside the hex's edge (its outline {@code hex}), {@code width} wide, in the
   *  highlight's own colour made opaque enough to read, instead of filling the hex. */
  public static void ring(Graphics2D g0, Shape hex, Color c, float width) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.clip(hex);   // inside the edge only
    g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(150, c.getAlpha())));
    g.setStroke(new BasicStroke(width * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(hex);
    g.dispose();
  }
}
