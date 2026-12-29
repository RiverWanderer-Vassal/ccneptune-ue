package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One shadow for a unit's figures (core standard "Figures cast one shadow for the group"; Mark, 29 Dec 2026: "shadowing
 * should be done for the group as a whole, not individual figures and definitely not obscuring other figures"): the union
 * of the figures' foot ellipses, softened, drawn once on the ground before any figure, so it never darkens a figure. No
 * per-figure ellipse or silhouette. Core v0.135.0.
 */
public final class GroupShadow {
  private GroupShadow() { }
  public static final Color COLOUR = new Color(25, 22, 8);
  /** How dark at its heart (0..1). */
  public static final double STRENGTH = 0.38;

  /** The foot ellipse of a figure drawn w wide with its feet at (footX, footY): 0.46 of its width each way, 0.3 as deep. */
  public static Ellipse2D foot(double footX, double footY, double w) {
    double rx = w * 0.46, ry = rx * 0.30;
    return new Ellipse2D.Double(footX - rx, footY - ry, rx * 2, ry * 2);
  }

  private static final Map<String, BufferedImage> CACHE = new LinkedHashMap<String, BufferedImage>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 256; }
  };

  /** Draws the group's shadow: feet in g's coordinates (any transform), drawn before the figures. */
  public static void paint(Graphics2D g, List<? extends Shape> feet) {
    if (feet == null || feet.isEmpty()) return;
    Area u = new Area(); for (Shape s : feet) u.add(new Area(s));
    Rectangle2D b = u.getBounds2D(); if (b.isEmpty()) return;
    double depth = Double.MAX_VALUE; for (Shape s : feet) depth = Math.min(depth, s.getBounds2D().getHeight());
    double blur = Math.max(0.5, depth * 0.5 * 0.6);   // the softening: about 0.6 of an ellipse's half depth
    AffineTransform t = g.getTransform();
    double k = Math.max(0.25, Math.min(8, Math.hypot(t.getScaleX(), t.getShearY())));   // pixels per unit, for a crisp edge
    double pad = blur * 3;
    int w = (int) Math.ceil((b.getWidth() + 2 * pad) * k), h = (int) Math.ceil((b.getHeight() + 2 * pad) * k);
    if (w <= 0 || h <= 0 || w > 4000 || h > 4000) return;
    StringBuilder key = new StringBuilder().append(w).append('x').append(h).append(':').append(Math.round(blur * k * 10));
    for (Shape s : feet) { Rectangle2D r = s.getBounds2D(); key.append(';').append(Math.round((r.getX() - b.getX()) * k)).append(',').append(Math.round((r.getY() - b.getY()) * k)).append(',').append(Math.round(r.getWidth() * k)).append(',').append(Math.round(r.getHeight() * k)); }
    BufferedImage im;
    synchronized (CACHE) { im = CACHE.get(key.toString()); }
    if (im == null) {
      im = mask(u, b, pad, k, w, h, blur * k);
      synchronized (CACHE) { CACHE.put(key.toString(), im); }
    }
    Graphics2D gg = (Graphics2D) g.create();
    gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gg.drawImage(im, new AffineTransform(1 / k, 0, 0, 1 / k, b.getX() - pad, b.getY() - pad), null);
    gg.dispose();
  }

  static BufferedImage mask(Area u, Rectangle2D b, double pad, double k, int w, int h, double blurPx) {
    float[] a = new float[w * h];
    BufferedImage m = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
    Graphics2D mg = m.createGraphics(); mg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    mg.setColor(Color.WHITE); mg.transform(new AffineTransform(k, 0, 0, k, -(b.getX() - pad) * k, -(b.getY() - pad) * k)); mg.fill(u); mg.dispose();
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) a[y * w + x] = (m.getRaster().getSample(x, y, 0)) / 255f;
    int r = Math.max(1, (int) Math.round(blurPx / 1.7));   // three box passes approximate a Gaussian of blurPx
    for (int p = 0; p < 3; p++) { a = boxH(a, w, h, r); a = boxV(a, w, h, r); }
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    int rgb = COLOUR.getRGB() & 0xffffff;
    for (int i = 0; i < a.length; i++) { int al = (int) Math.round(Math.min(1, a[i]) * STRENGTH * 255); out.setRGB(i % w, i / w, (al << 24) | rgb); }
    return out;
  }
  static float[] boxH(float[] a, int w, int h, int r) {
    float[] o = new float[a.length]; float n = 2 * r + 1;
    for (int y = 0; y < h; y++) { float s = 0; int row = y * w;
      for (int x = -r; x <= r; x++) s += a[row + Math.max(0, Math.min(w - 1, x))];
      for (int x = 0; x < w; x++) { o[row + x] = s / n; s += a[row + Math.min(w - 1, x + r + 1)] - a[row + Math.max(0, x - r)]; } }
    return o;
  }
  static float[] boxV(float[] a, int w, int h, int r) {
    float[] o = new float[a.length]; float n = 2 * r + 1;
    for (int x = 0; x < w; x++) { float s = 0;
      for (int y = -r; y <= r; y++) s += a[Math.max(0, Math.min(h - 1, y)) * w + x];
      for (int y = 0; y < h; y++) { o[y * w + x] = s / n; s += a[Math.min(h - 1, y + r + 1) * w + x] - a[Math.max(0, y - r) * w + x]; } }
    return o;
  }
}
