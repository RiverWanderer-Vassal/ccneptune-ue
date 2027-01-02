// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Types.Face;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * Battle dice thrown onto the battlefield (#189, Mark, 10 Nov 2026: a dice-rolling effect like Memoir '44's, as a display
 * option instead of the dice tray). Each die is a cube with rounded corners; its faces carry the module's own die art
 * (BoardCanvas.face) as square labels inset at 74%, one of each CCA face: light, medium, heavy, leader, flag, swords. Seen orthographically, tilted 22° and turned 20°, so the top and two sides show, lit from the upper left.
 * <p>
 * The face that lands up is the face already rolled (the secure roll in {@code Game.rolls}): this is only a picture of a
 * roll that has been made. Ported from CCN UE 0.1.137 (itself from the training video's renderer, dice3d.py); only the
 * faces, their art and the body colour differ (possibly core: the face list and art as a parameter).
 */
final class Dice3D {
  private Dice3D() {}
  static final Face[] ORDER = { Face.LIGHT, Face.MEDIUM, Face.HEAVY, Face.RAM, Face.FLAG, Face.SWORD };   // +Z, -Z, +X, -X, +Y, -Y
  static final double[][] NORMALS = { { 0, 0, 1 }, { 0, 0, -1 }, { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 } };
  static final double[][][] AXES = { { { 1, 0, 0 }, { 0, -1, 0 } }, { { -1, 0, 0 }, { 0, -1, 0 } }, { { 0, 0, -1 }, { 0, -1, 0 } },
      { { 0, 0, 1 }, { 0, -1, 0 } }, { { 1, 0, 0 }, { 0, 0, 1 } }, { { 1, 0, 0 }, { 0, 0, -1 } } };
  static final int TEX = 128;
  static final double[] VIEW = qmul(quat(new double[] { 1, 0, 0 }, Math.toRadians(-22)), quat(new double[] { 0, 0, 1 }, Math.toRadians(20)));
  static final double[][] ALIGN = { quat(new double[] { 1, 0, 0 }, 0), quat(new double[] { 1, 0, 0 }, Math.PI), quat(new double[] { 0, 1, 0 }, -Math.PI / 2),
      quat(new double[] { 0, 1, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, -Math.PI / 2) };
  /** The die's body colour (0..1): CCA's dice are pale wood. */
  static final double[] BODY = { 0.86, 0.80, 0.68 };
  static final double[] LIGHT = norm(new double[] { -0.35, -0.55, 0.76 });

  // ---------------------------------------------------------------- quaternions
  static double[] quat(double[] axis, double ang) { double[] a = norm(axis.clone()); double s = Math.sin(ang / 2); return new double[] { Math.cos(ang / 2), a[0] * s, a[1] * s, a[2] * s }; }
  static double[] qmul(double[] a, double[] b) {
    return new double[] { a[0] * b[0] - a[1] * b[1] - a[2] * b[2] - a[3] * b[3], a[0] * b[1] + a[1] * b[0] + a[2] * b[3] - a[3] * b[2],
        a[0] * b[2] - a[1] * b[3] + a[2] * b[0] + a[3] * b[1], a[0] * b[3] + a[1] * b[2] - a[2] * b[1] + a[3] * b[0] };
  }
  static double[][] qmat(double[] q) {
    double w = q[0], x = q[1], y = q[2], z = q[3];
    return new double[][] { { 1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w) }, { 2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w) },
        { 2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y) } };
  }
  static double[] norm(double[] v) { double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); if (l > 0) for (int i = 0; i < v.length; i++) v[i] /= l; return v; }
  static double[] mul(double[][] m, double[] v) { return new double[] { m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2], m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2], m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2] }; }
  static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

  // ---------------------------------------------------------------- face art
  private static final Map<Face, int[]> TEXTURES = new EnumMap<>(Face.class);
  /** A face's label: the die art, square, with slightly rounded corners (ARGB, TEX × TEX). */
  static int[] texture(Face f) {
    return TEXTURES.computeIfAbsent(f, k -> {
      BufferedImage src = BoardCanvas.face(k);
      BufferedImage t = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = t.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setClip(new java.awt.geom.RoundRectangle2D.Double(0, 0, TEX, TEX, TEX * 0.14, TEX * 0.14));
      if (src != null) g.drawImage(src, 0, 0, TEX, TEX, null);
      else { g.setColor(new Color(0xeeeadf)); g.fillRect(0, 0, TEX, TEX); g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.BOLD, 40)); g.drawString(k.name().substring(0, 1), 8, TEX / 2 + 14); }
      g.dispose();
      return t.getRGB(0, 0, TEX, TEX, null, 0, TEX);
    });
  }

  // ---------------------------------------------------------------- one throw
  /** One die thrown: its rolled face, where it comes from and lands (board units), and its own spin and timing. */
  static final class Throw {
    final Face face; final double[] qf, axis; final double spin, dur, delay, sx, sy, lx, ly;
    final int yawStep;
    Throw(Face face, double sx, double sy, double lx, double ly, long seed, double extraDelay) {
      this.face = face; this.sx = sx; this.sy = sy; this.lx = lx; this.ly = ly;
      Random r = new Random(seed);
      yawStep = r.nextInt(15) - 7;   // a small turn, in steps of 2° (so a die at rest is drawn from a cache)
      int idx = Arrays.asList(ORDER).indexOf(face); if (idx < 0) idx = 0;
      qf = qmul(VIEW, qmul(quat(new double[] { 0, 0, 1 }, Math.toRadians(yawStep * 2)), ALIGN[idx]));
      axis = norm(new double[] { r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1 });
      spin = (5 + r.nextDouble() * 2) * 2 * Math.PI;
      dur = 1.35 + r.nextDouble() * 0.25; delay = r.nextDouble() * 0.15 + extraDelay;
    }
    /** Progress 0..1 at t seconds after the throw (negative: not yet thrown). */
    double k(double t) { return (t - delay) / dur; }
    boolean landed(double t) { return k(t) >= 1; }
    /** The total time until this die has settled (seconds). */
    double end() { return delay + dur; }
  }

  private static final Map<String, BufferedImage> REST = new LinkedHashMap<String, BufferedImage>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 96; }
  };

  /**
   * Draw a thrown die at t seconds after the throw, centred on its path, size board units along an edge (18 mm is
   * 43.3 board units). The picture is rendered at the screen's own resolution; a die at rest is drawn from a cache.
   */
  static void paint(Graphics2D g, Throw d, double t, double size) {
    double k = d.k(t); if (k < 0) return;
    k = Math.min(1, k);
    double e = 1 - Math.pow(1 - k, 3);
    double bounce = Math.abs(Math.sin(k * Math.PI * 3.2)) * Math.pow(1 - k, 1.5) * 0.35;
    double px = d.sx + (d.lx - d.sx) * e, py = d.sy + (d.ly - d.sy) * e;
    // the shadow on the board, smaller and fainter as the die rises
    double sw = size * 0.62 * (1 - bounce * 0.4);
    Paint p0 = g.getPaint();
    float[] fr = { 0f, 1f }; Color[] cs = { new Color(15, 20, 10, (int) (120 * (1 - bounce))), new Color(15, 20, 10, 0) };
    g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(px + size * 0.08, py + size * 0.2), (float) Math.max(1, sw),
        new java.awt.geom.Point2D.Double(px + size * 0.08, py + size * 0.2), fr, cs, MultipleGradientPaint.CycleMethod.NO_CYCLE,
        MultipleGradientPaint.ColorSpaceType.SRGB, new java.awt.geom.AffineTransform(1, 0, 0, 0.6, 0, (py + size * 0.2) * 0.4)));
    g.fill(new java.awt.geom.Ellipse2D.Double(px + size * 0.08 - sw, py + size * 0.2 - sw * 0.6, sw * 2, sw * 1.2));
    g.setPaint(p0);
    double s = size * (1 + bounce * 0.5);
    double cy = py - bounce * size * 0.6;
    double dev = Math.abs(g.getTransform().getScaleX()); if (dev <= 0) dev = 1;
    int half = Math.max(4, (int) Math.ceil(s * 0.9 * dev));   // the cube's outline reaches √3/2 of an edge from its centre
    BufferedImage im;
    if (k >= 1) {
      String key = d.face + "|" + d.yawStep + "|" + half;
      im = REST.get(key);
      if (im == null) { im = render(d.qf, half, s * dev / 2); REST.put(key, im); }
    } else im = render(qmul(d.qf, quat(d.axis, d.spin * (1 - e))), half, s * dev / 2);
    java.awt.geom.AffineTransform at = g.getTransform();
    g.translate(px, cy); g.scale(1 / dev, 1 / dev);
    g.drawImage(im, -half, -half, null);
    g.setTransform(at);
  }

  /** The cube in orientation q, half-edge h pixels, on a transparent square of 2·half pixels. */
  static BufferedImage render(double[] q, int half, double h) {
    int n = half * 2;
    BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
    int[] px = new int[n * n];
    double[][] R = qmat(q);
    List<double[]> faces = new ArrayList<>();   // {nz, index}
    double[][] nr = new double[6][];
    for (int i = 0; i < 6; i++) { nr[i] = mul(R, NORMALS[i]); if (nr[i][2] > 0.02) faces.add(new double[] { nr[i][2], i }); }
    faces.sort(Comparator.comparingDouble(a -> a[0]));   // back to front
    final double rr = 0.26, inset = 0.74, ss = 4;   // 2×2 supersampling at the edges, below
    for (double[] fz : faces) {
      int i = (int) fz[1]; double[] nv = nr[i];
      double[] a = mul(R, AXES[i][0]), b = mul(R, AXES[i][1]);
      // screen (x right, y down) of face point (u, v): c + u·a + v·b, projected as (x, -y)
      double m00 = a[0], m01 = b[0], m10 = -a[1], m11 = -b[1], ox = nv[0], oy = -nv[1];
      double det = m00 * m11 - m01 * m10; if (Math.abs(det) < 1e-4) continue;
      double i00 = m11 / det, i01 = -m01 / det, i10 = -m10 / det, i11 = m00 / det;
      double lit = Math.max(0, dot(nv, LIGHT));
      double shade = 0.45 + 0.55 * lit, sheen = Math.pow(lit, 3);
      int br = clamp(255 * (BODY[0] * shade + 0.16 * sheen)), bg = clamp(255 * (BODY[1] * shade + 0.16 * sheen)), bb = clamp(255 * (BODY[2] * shade + 0.17 * sheen));
      int[] tex = texture(ORDER[i]);
      double art = 0.62 + 0.38 * shade;
      for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
        // 4 samples a pixel for a clean edge
        int cnt = 0; double ar = 0, ag = 0, ab = 0;
        for (int sy = 0; sy < 2; sy++) for (int sx = 0; sx < 2; sx++) {
          double sxp = (x + 0.25 + sx * 0.5 - half) / h - ox, syp = (y + 0.25 + sy * 0.5 - half) / h - oy;
          double u = i00 * sxp + i01 * syp, v = i10 * sxp + i11 * syp;
          double au = Math.abs(u), av = Math.abs(v);
          if (au > 1 || av > 1) continue;
          double dx = Math.max(au - (1 - rr), 0), dy = Math.max(av - (1 - rr), 0);
          if (dx * dx + dy * dy > rr * rr) continue;
          cnt++;
          double cr = br, cg = bg, cb = bb;
          double tu = (u / inset + 1) / 2 * (TEX - 1), tv = (v / inset + 1) / 2 * (TEX - 1);
          if (tu >= 0 && tu <= TEX - 1 && tv >= 0 && tv <= TEX - 1) {
            int c = tex[(int) tv * TEX + (int) tu]; double al = (c >>> 24) / 255.0;
            if (al > 0) { cr = cr * (1 - al) + ((c >> 16) & 255) * art * al; cg = cg * (1 - al) + ((c >> 8) & 255) * art * al; cb = cb * (1 - al) + (c & 255) * art * al; }
          }
          ar += cr; ag += cg; ab += cb;
        }
        if (cnt == 0) continue;
        int idx = y * n + x, prev = px[idx];
        double cov = cnt / ss, pa = (prev >>> 24) / 255.0;
        // over what is already drawn (a nearer face covers a farther one)
        double r = ar / cnt * cov + ((prev >> 16) & 255) * pa * (1 - cov), gg = ag / cnt * cov + ((prev >> 8) & 255) * pa * (1 - cov), bl = ab / cnt * cov + (prev & 255) * pa * (1 - cov);
        double oa = cov + pa * (1 - cov);
        if (oa > 0) { r /= oa; gg /= oa; bl /= oa; }
        px[idx] = ((int) Math.round(oa * 255) << 24) | (clamp(r) << 16) | (clamp(gg) << 8) | clamp(bl);
      }
    }
    out.setRGB(0, 0, n, n, px, 0, n);
    return out;
  }
  static int clamp(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }
}
