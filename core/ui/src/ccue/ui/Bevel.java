package ccue.ui;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The bevel every counter and marker wears in the flat views, in every C&amp;C UE module (Mark, 1 Jan 2027: counters
 * face-on "with a bevel"; 18:42: "It's a general rule for markers"): lit along the top and left edges, shaded along the
 * bottom and right, a fine dark outline, all taken from the picture's own outline, so a round counter and a square
 * marker both get it. Napoleonics' square, Battalion Mass, Hungarian +1 and Paper Strength counters, Ancients' special
 * unit marker, and any other counter or marker. Cached per picture.
 */
public final class Bevel {
  private Bevel() {}
  private static final Map<BufferedImage, BufferedImage> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

  /** The bevel's width as a share of the picture's shorter side, and how much it lightens and darkens (0 to 1). */
  public static final double WIDTH = 0.10, LIGHT = 0.7, DARK = 0.65, LINE = 0.7;

  /** The picture with its bevel (a new picture; the same one back for the same picture). */
  public static BufferedImage of(BufferedImage im) {
    if (im == null) return null;
    return CACHE.computeIfAbsent(im, Bevel::make);
  }

  static BufferedImage make(BufferedImage im) {
    int w = im.getWidth(), h = im.getHeight(), b = (int) Math.max(2, Math.round(Math.min(w, h) * WIDTH));
    BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < h; y++)
      for (int x = 0; x < w; x++) {
        int c = im.getRGB(x, y), a = c >>> 24; if (a == 0) continue;
        int r = (c >> 16) & 255, g = (c >> 8) & 255, bl = c & 255; double lit = 0, dark = 0, line = 0;
        for (int i = 1; i <= b; i++) {
          if (alpha(im, x - i, y - i) < 128) lit = Math.max(lit, 1 - (i - 1.0) / b);
          if (alpha(im, x + i, y + i) < 128) dark = Math.max(dark, 1 - (i - 1.0) / b);
        }
        if (alpha(im, x - 1, y) < 128 || alpha(im, x + 1, y) < 128 || alpha(im, x, y - 1) < 128 || alpha(im, x, y + 1) < 128) line = 1;
        double L = lit * LIGHT, D = Math.max(dark * DARK, line * LINE);
        r = (int) (r + (255 - r) * L); g = (int) (g + (255 - g) * L); bl = (int) (bl + (255 - bl) * L);
        r = (int) (r * (1 - D)); g = (int) (g * (1 - D)); bl = (int) (bl * (1 - D));
        o.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | bl);
      }
    return o;
  }

  static int alpha(BufferedImage im, int x, int y) { return x < 0 || y < 0 || x >= im.getWidth() || y >= im.getHeight() ? 0 : im.getRGB(x, y) >>> 24; }
}
