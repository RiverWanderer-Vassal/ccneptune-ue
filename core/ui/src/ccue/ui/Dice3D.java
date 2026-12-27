package ccue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Function;

/**
 * Battle dice thrown onto the battlefield: a rounded cube, rendered in software, that flies from the unit that rolled,
 * tumbles and settles with the rolled face up, at true size against the hex (CCN UE #189; CCA 0.1.249 drawn after GMT's
 * own dice, Mark, 30 Nov 2026, with a photo: "The dice are 17mm but the face is about 16mm diameter, the corner and
 * edges being rounded ... Leader is opposite face to swords").
 * <p>
 * Game-neutral: a game gives the six faces in opposite pairs, each face's art, the body colour and the die's and the
 * printed face's size in mm. The face that lands up is the face already rolled (the game's secure roll): this is only
 * a picture of a roll that has been made. Seen orthographically, tilted 22° and turned 20°, so the top and two sides
 * show, lit from the upper left. A die at rest is drawn from a cache; pictures are made at the screen's resolution.
 *
 * @param <F> the game's die face type
 */
public final class Dice3D<F> {
  /** GMT's black C&C dice (CCA, and the look Mark chose for CCM and CCSB): glossy black, symbols printed on. */
  public static final Color GMT_BLACK = new Color(17, 17, 20);
  /** GMT's C&C dice: a 17 mm cube, the symbol about 16 mm across (Mark's photo, 30 Nov 2026). */
  public static final double GMT_EDGE_MM = 17, GMT_FACE_MM = 16;
  /** GMT's C&C boards: 54 mm across a hex's flats (CCN, CCA, CCM, CCSB). */
  public static final double GMT_HEX_MM = 54;

  /** The die's edge and its face's printed area (mm): the art covers faceMm / edgeMm of a face. */
  public final double edgeMm, faceMm;
  private final List<F> order;
  private final Function<F, BufferedImage> art;
  private final double[] body;

  /**
   * @param faces the six faces in opposite pairs: +Z, -Z, +X, -X, +Y, -Y (so faces 0/1, 2/3 and 4/5 are opposite;
   *              on GMT's CCA dice light/heavy, medium/flag, leader/swords)
   * @param art   each face's picture (square; null draws the face's initial)
   * @param body  the cube's colour
   */
  public Dice3D(List<F> faces, Function<F, BufferedImage> art, Color body, double edgeMm, double faceMm) {
    if (faces.size() != 6) throw new IllegalArgumentException("a die has six faces: " + faces);
    this.order = List.copyOf(faces); this.art = art; this.edgeMm = edgeMm; this.faceMm = faceMm;
    this.body = new double[] { body.getRed() / 255.0, body.getGreen() / 255.0, body.getBlue() / 255.0 };
  }
  /** GMT's look: glossy black, 17 mm with a 16 mm face. */
  public static <F> Dice3D<F> gmt(List<F> faces, Function<F, BufferedImage> art) { return new Dice3D<>(faces, art, GMT_BLACK, GMT_EDGE_MM, GMT_FACE_MM); }

  /** The faces in opposite pairs, as given. */
  public List<F> faces() { return order; }
  /** The face opposite f (the face down when f is up). */
  public F opposite(F f) { int i = order.indexOf(f); return i < 0 ? null : order.get(i ^ 1); }
  /** The die's edge in board units, true to size: unitsPerMm board units to a mm of the real board. */
  public double edge(double unitsPerMm) { return edgeMm * unitsPerMm; }
  /** Board units per mm for a board whose hex is hexFlats board units across the flats and hexMm across in reality. */
  public static double unitsPerMm(double hexFlats, double hexMm) { return hexFlats / hexMm; }

  static final double[][] NORMALS = { { 0, 0, 1 }, { 0, 0, -1 }, { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 } };
  static final double[][][] AXES = { { { 1, 0, 0 }, { 0, -1, 0 } }, { { -1, 0, 0 }, { 0, -1, 0 } }, { { 0, 0, -1 }, { 0, -1, 0 } },
      { { 0, 0, 1 }, { 0, -1, 0 } }, { { 1, 0, 0 }, { 0, 0, 1 } }, { { 1, 0, 0 }, { 0, 0, -1 } } };
  static final int TEX = 128;
  static final double[] VIEW = qmul(quat(new double[] { 1, 0, 0 }, Math.toRadians(-22)), quat(new double[] { 0, 0, 1 }, Math.toRadians(20)));
  // each face turned up; the -Z face about Y, not X, so its art lands the right way up (CCA, 23 Nov 2026: the medium
  // die's triangle had pointed up)
  static final double[][] ALIGN = { quat(new double[] { 1, 0, 0 }, 0), quat(new double[] { 0, 1, 0 }, Math.PI), quat(new double[] { 0, 1, 0 }, -Math.PI / 2),
      quat(new double[] { 0, 1, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, Math.PI / 2), quat(new double[] { 1, 0, 0 }, -Math.PI / 2) };
  static final double[] LIGHT = norm(new double[] { -0.35, -0.55, 0.76 });
  static final double[] HALF = norm(new double[] { LIGHT[0], LIGHT[1], LIGHT[2] + 1 });
  /** How round the corners and edges are (of a half-edge): the die is a true rounded box, traced per pixel, so its
   *  outline is rounded everywhere and transparent outside (CCA 0.1.252; Mark, 30 Nov 2026: "dice corners - should
   *  be transparent"). */
  static final double ROUND = 0.32;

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
  private final Map<Integer, int[]> textures = new HashMap<>();
  /** Face i's label: its art, square, with slightly rounded corners (ARGB, TEX × TEX). */
  int[] texture(int i) {
    synchronized (textures) {
      return textures.computeIfAbsent(i, k -> {
        F f = order.get(k);
        BufferedImage src = art == null ? null : art.apply(f);
        BufferedImage t = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = t.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setClip(new java.awt.geom.RoundRectangle2D.Double(0, 0, TEX, TEX, TEX * 0.14, TEX * 0.14));
        if (src != null) g.drawImage(src, 0, 0, TEX, TEX, null);
        else { g.setColor(new Color(0xeeeadf)); g.fillRect(0, 0, TEX, TEX); g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.BOLD, 40)); g.drawString(String.valueOf(f).substring(0, 1), 8, TEX / 2 + 14); }
        g.dispose();
        return t.getRGB(0, 0, TEX, TEX, null, 0, TEX);
      });
    }
  }

  // ---------------------------------------------------------------- one throw
  /** One die thrown: its rolled face, where it comes from and lands (board units), and its own spin and timing. */
  public static final class Throw<F> {
    public final F face;
    /** Where it comes from and lands (board units). */
    public final double sx, sy, lx, ly;
    final double[] qf, axis; final double spin, dur, delay;
    final int faceIdx, yawStep;
    Throw(F face, int faceIdx, double sx, double sy, double lx, double ly, long seed, double extraDelay) {
      this.face = face; this.faceIdx = faceIdx; this.sx = sx; this.sy = sy; this.lx = lx; this.ly = ly;
      Random r = new Random(seed);
      yawStep = r.nextInt(15) - 7;   // a small turn, in steps of 2° (so a die at rest is drawn from a cache)
      qf = qmul(VIEW, qmul(quat(new double[] { 0, 0, 1 }, Math.toRadians(yawStep * 2)), ALIGN[faceIdx]));
      axis = norm(new double[] { r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1 });
      spin = (5 + r.nextDouble() * 2) * 2 * Math.PI;
      dur = 1.35 + r.nextDouble() * 0.25; delay = r.nextDouble() * 0.15 + extraDelay;
    }
    /** Progress 0..1 at t seconds after the throw (negative: not yet thrown). */
    public double k(double t) { return (t - delay) / dur; }
    public boolean landed(double t) { return k(t) >= 1; }
    /** The total time until this die has settled (seconds). */
    public double end() { return delay + dur; }
  }

  /** A die showing face, thrown from (sx, sy) to land at (lx, ly) (board units); seed gives its own spin and timing,
   *  extraDelay holds it back (seconds). */
  public Throw<F> toss(F face, double sx, double sy, double lx, double ly, long seed, double extraDelay) {
    int idx = order.indexOf(face); if (idx < 0) idx = 0;
    return new Throw<>(face, idx, sx, sy, lx, ly, seed, extraDelay);
  }

  private final Map<String, BufferedImage> rest = new LinkedHashMap<String, BufferedImage>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 96; }
  };

  /**
   * Draw a thrown die at t seconds after the throw, centred on its path, size board units along an edge
   * ({@link #edge}). The picture is rendered at the screen's own resolution; a die at rest is drawn from a cache.
   */
  public void paint(Graphics2D g, Throw<F> d, double t, double size) {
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
      String key = d.faceIdx + "|" + d.yawStep + "|" + half;
      synchronized (rest) { im = rest.get(key); }
      if (im == null) { im = render(d.qf, half, s * dev / 2); synchronized (rest) { rest.put(key, im); } }
    } else im = render(qmul(d.qf, quat(d.axis, d.spin * (1 - e))), half, s * dev / 2);
    java.awt.geom.AffineTransform at = g.getTransform();
    g.translate(px, cy); g.scale(1 / dev, 1 / dev);
    g.drawImage(im, -half, -half, null);
    g.setTransform(at);
  }

  /** The die at rest with face up, edge px pixels along an edge, on a transparent square (for previews and tests). */
  public BufferedImage still(F face, int edgePx) {
    Throw<F> d = toss(face, 0, 0, 0, 0, 0, 0);
    int half = Math.max(4, (int) Math.ceil(edgePx * 0.9));
    return render(qmul(VIEW, ALIGN[d.faceIdx]), half, edgePx / 2.0);
  }

  /** The cube in orientation q, half-edge h pixels, on a transparent square of 2·half pixels. */
  BufferedImage render(double[] q, int half, double h) {
    int n = half * 2;
    BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
    int[] px = new int[n * n];
    double[][] R = qmat(q);
    final double rad = ROUND, in = 1 - ROUND, inset = faceMm / edgeMm * 0.97, far = Math.sqrt(3) + 0.01;
    double[] d = { -R[2][0], -R[2][1], -R[2][2] };   // the ray (0, 0, -1) in the die's space: Rᵀ·(0, 0, -1)
    int[][] tex = new int[6][]; for (int i = 0; i < 6; i++) tex[i] = texture(i);
    for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
      int cnt = 0; double ar = 0, ag = 0, ab = 0;
      for (int sy = 0; sy < 2; sy++) for (int sx = 0; sx < 2; sx++) {
        double vx = (x + 0.25 + sx * 0.5 - half) / h, vy = -((y + 0.25 + sy * 0.5 - half) / h);
        if (vx * vx + vy * vy > far * far) continue;
        // the ray's start, in front of the die, in the die's space: Rᵀ·(vx, vy, far)
        double ox = R[0][0] * vx + R[1][0] * vy + R[2][0] * far, oy = R[0][1] * vx + R[1][1] * vy + R[2][1] * far, oz = R[0][2] * vx + R[1][2] * vy + R[2][2] * far;
        double t = 0, px0 = 0, py0 = 0, pz0 = 0; boolean hit = false;
        for (int k = 0; k < 40 && t < 2 * far; k++) {
          px0 = ox + d[0] * t; py0 = oy + d[1] * t; pz0 = oz + d[2] * t;
          double qx = Math.abs(px0) - in, qy = Math.abs(py0) - in, qz = Math.abs(pz0) - in;
          double mx = Math.max(qx, 0), my = Math.max(qy, 0), mz = Math.max(qz, 0);
          double sd = Math.sqrt(mx * mx + my * my + mz * mz) + Math.min(Math.max(qx, Math.max(qy, qz)), 0) - rad;
          if (sd < 2e-4) { hit = true; break; }
          t += sd;
        }
        if (!hit) continue;
        cnt++;
        // the normal: out from the nearest point of the inner box
        double qx = Math.abs(px0) - in, qy = Math.abs(py0) - in, qz = Math.abs(pz0) - in;
        double[] nl;
        if (qx <= 0 && qy <= 0 && qz <= 0) nl = qx >= qy && qx >= qz ? new double[] { Math.signum(px0), 0, 0 } : qy >= qz ? new double[] { 0, Math.signum(py0), 0 } : new double[] { 0, 0, Math.signum(pz0) };
        else nl = norm(new double[] { Math.signum(px0) * Math.max(qx, 0), Math.signum(py0) * Math.max(qy, 0), Math.signum(pz0) * Math.max(qz, 0) });
        double[] nv = mul(R, nl);
        double lit = Math.max(0, dot(nv, LIGHT)), shade = 0.45 + 0.55 * lit, sheen = Math.pow(lit, 3);
        double cr = 255 * (body[0] * shade + 0.10 * sheen), cg = 255 * (body[1] * shade + 0.10 * sheen), cb = 255 * (body[2] * shade + 0.11 * sheen);
        // the face it belongs to: the axis the point lies furthest along
        double ax = Math.abs(px0), ay = Math.abs(py0), az = Math.abs(pz0);
        int f = az >= ax && az >= ay ? (pz0 > 0 ? 0 : 1) : ax >= ay ? (px0 > 0 ? 2 : 3) : (py0 > 0 ? 4 : 5);
        double[] fa = AXES[f][0], fb = AXES[f][1], fn = NORMALS[f];
        double u = px0 * fa[0] + py0 * fa[1] + pz0 * fa[2], v = px0 * fb[0] + py0 * fb[1] + pz0 * fb[2];
        double flat = dot(nl, fn), w = flat >= 0.97 ? 1 : flat <= 0.8 ? 0 : (flat - 0.8) / 0.17;   // the art on the flat, fading over the edge
        double tu = (u / inset + 1) / 2 * (TEX - 1), tv = (v / inset + 1) / 2 * (TEX - 1);
        if (w > 0 && tu >= 0 && tu <= TEX - 1 && tv >= 0 && tv <= TEX - 1) {
          int c = tex[f][(int) tv * TEX + (int) tu]; double al = (c >>> 24) / 255.0 * w, art = 0.62 + 0.38 * shade;
          if (al > 0) { cr = cr * (1 - al) + ((c >> 16) & 255) * art * al; cg = cg * (1 - al) + ((c >> 8) & 255) * art * al; cb = cb * (1 - al) + (c & 255) * art * al; }
        }
        double gl = Math.pow(Math.max(0, dot(nv, HALF)), 24) * 0.55;   // the gloss
        cr += (255 - cr) * gl; cg += (255 - cg) * gl; cb += (255 - cb) * gl;
        ar += cr; ag += cg; ab += cb;
      }
      if (cnt == 0) continue;
      double cov = cnt / 4.0;
      px[y * n + x] = ((int) Math.round(cov * 255) << 24) | (clamp(ar / cnt) << 16) | (clamp(ag / cnt) << 8) | clamp(ab / cnt);
    }
    out.setRGB(0, 0, n, n, px, 0, n);
    return out;
  }
  static int clamp(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }
}
