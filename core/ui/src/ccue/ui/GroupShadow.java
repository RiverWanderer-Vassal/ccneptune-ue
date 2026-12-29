package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One shadow for a unit's figures (core standard "Figures cast one shadow for the group"; Mark, 29 Dec 2026: "shadowing
 * should be done for the group as a whole, not individual figures and definitely not obscuring other figures"): the union
 * of the figures' foot ellipses, softened, drawn once on the ground before any figure, so it never darkens a figure. No
 * per-figure ellipse on the ground. Core v0.135.0.
 *
 * <p>Figure on figure ({@link Edges}, core v0.149.0; Mark, 29 Dec 2026: "the figure on figure shadow is ok as long as it is
 * very feint", strengths approved with "ok+"): each figure casts a very faint soft edge on the figures already drawn behind
 * it, and only on them, never on the ground (the ground has the group shadow).
 */
public final class GroupShadow {
  private GroupShadow() { }
  public static final Color COLOUR = new Color(25, 22, 8);
  /** How dark at its heart (0..1). */
  public static final double STRENGTH = 0.38;

  /** How dark the figure-on-figure edge is at most (0..1): very faint. */
  public static final double EDGE = 0.14;
  /** The edge's softening, in board units at 1x (2 px). */
  public static final double EDGE_BLUR = 2;
  /** The edge falls toward the back: this share of the figure's width to the left, and of its height up. */
  public static final double EDGE_DX = 0.10, EDGE_DY = 0.04;

  /**
   * One unit's figures, drawn back to front: call {@link #before} just before each figure is drawn and {@link #after}
   * once it is. The first figure casts nothing; each later one lays its blurred silhouette, offset toward the back,
   * clipped to the figures already drawn.
   */
  public static final class Edges {
    private final List<Object[]> drawn = new ArrayList<>();
    /** Paints the faint edge of figure {@code fig}, about to be drawn at (x, y, w, h) in g's coordinates. */
    public void before(Graphics2D g, BufferedImage fig, double x, double y, double w, double h) {
      if (drawn.isEmpty() || fig == null || w <= 0 || h <= 0) return;
      AffineTransform t = g.getTransform();
      double k = Math.max(0.25, Math.min(8, Math.hypot(t.getScaleX(), t.getShearY())));
      double blurPx = EDGE_BLUR * k, pad = EDGE_BLUR * 3;
      double sx = x - EDGE_DX * w, sy = y - EDGE_DY * h, ox = sx - pad, oy = sy - pad;
      int W = (int) Math.ceil((w + 2 * pad) * k), H = (int) Math.ceil((h + 2 * pad) * k);
      if (W <= 0 || H <= 0 || W > 3000 || H > 3000) return;
      float[] sil = silhouette(fig, W, H, (pad) * k, w * k, h * k, blurPx);
      BufferedImage m = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
      Graphics2D mg = m.createGraphics();
      mg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      for (Object[] d : drawn) {
        double dx = (Double) d[1], dy = (Double) d[2], dw = (Double) d[3], dh = (Double) d[4];
        mg.drawImage((BufferedImage) d[0], (int) Math.round((dx - ox) * k), (int) Math.round((dy - oy) * k), (int) Math.round(dw * k), (int) Math.round(dh * k), null);
      }
      mg.dispose();
      BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
      int rgb = COLOUR.getRGB() & 0xffffff; boolean any = false;
      for (int yy = 0; yy < H; yy++) for (int xx = 0; xx < W; xx++) {
        int behind = m.getRGB(xx, yy) >>> 24; if (behind == 0) continue;
        int a = (int) Math.round(Math.min(behind, Math.min(1f, sil[yy * W + xx]) * EDGE * 255));
        if (a > 0) { out.setRGB(xx, yy, (a << 24) | rgb); any = true; }
      }
      if (!any) return;
      Graphics2D gg = (Graphics2D) g.create();
      gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gg.drawImage(out, new AffineTransform(1 / k, 0, 0, 1 / k, ox, oy), null);
      gg.dispose();
    }
    /** Notes a figure just drawn at (x, y, w, h). */
    public void after(BufferedImage fig, double x, double y, double w, double h) {
      if (fig != null && w > 0 && h > 0) drawn.add(new Object[] {fig, x, y, w, h});
    }
    /** How many figures are noted. */
    public int size() { return drawn.size(); }
  }

  private static final Map<String, float[]> SIL = new LinkedHashMap<String, float[]>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, float[]> e) { return size() > 128; }
  };
  /** The figure's alpha at (pad, pad) in a W x H buffer, w x h pixels, blurred by blurPx. */
  static float[] silhouette(BufferedImage fig, int W, int H, double padPx, double wPx, double hPx, double blurPx) {
    String key = System.identityHashCode(fig) + ":" + W + "x" + H + ":" + Math.round(padPx * 10) + ":" + Math.round(wPx * 10) + "x" + Math.round(hPx * 10) + ":" + Math.round(blurPx * 10);
    float[] a;
    synchronized (SIL) { a = SIL.get(key); }
    if (a != null) return a;
    BufferedImage b = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D bg = b.createGraphics();
    bg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    bg.drawImage(fig, (int) Math.round(padPx), (int) Math.round(padPx), (int) Math.round(wPx), (int) Math.round(hPx), null);
    bg.dispose();
    a = new float[W * H];
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) a[y * W + x] = (b.getRGB(x, y) >>> 24) / 255f;
    int r = Math.max(1, (int) Math.round(blurPx / 1.7));
    for (int p = 0; p < 3; p++) { a = boxH(a, W, H, r); a = boxV(a, W, H, r); }
    synchronized (SIL) { SIL.put(key, a); }
    return a;
  }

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
