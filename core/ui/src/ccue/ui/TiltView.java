package ccue.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * The tilted battlefield (Mark, 25 Nov 2026: "How about a 3d perspective ala. TTS?" ... "If this is performant do it"): the
 * board seen from behind the player's own baseline, as from a chair at the table, with the blocks standing up on it.
 *
 * <p>How it stays quick (the UE standard: nothing slow on the event thread, every core used):
 * <ul>
 * <li>The board (map art, terrain tiles, rivers, section lines: everything the game's board painter draws) is drawn
 *     flat into a picture once per change of its key, then warped into perspective on the worker threads, in bands, one
 *     per core. The warped picture is kept and drawn with a single {@code drawImage} each frame; while a new one is being
 *     made (after a zoom or a pan) the last one is drawn in its place, scaled.</li>
 * <li>Everything else that lies on the board (highlights, arrows, outlines, labels) is drawn through
 *     {@link ProjectingGraphics}, which carries each shape's points through the same projection: straight lines stay
 *     straight, so a hex is six projected corners.</li>
 * <li>Pieces stand upright: each hex's pieces are drawn with an ordinary affine transform at that hex's place and
 *     scale ({@link #upright}), so the block pictures are drawn exactly as on the flat board, only placed and sized.</li>
 * </ul>
 *
 * <p>Coordinates: board units (the game's own) go through the projection {@link #H} to "tilt units", a plane
 * the size of the board's width; the game's canvas then applies its usual zoom and pan (ox, oy, scale) to tilt units, so
 * fitting, zooming and panning work unchanged. Core candidate (cc-ue-core docs/seeding.md, "Tilted board view").
 */
public final class TiltView {
  /** The camera's height above the table, in degrees (48: the whole battlefield in view, the far blocks still clear). */
  public static double ELEVATION = Double.parseDouble(System.getProperty("ccue.tilt.elevation", "45"));
  /** The lowest and highest camera the player may choose (Alt / Option + wheel): low enough to look along the lines,
   *  high enough to be nearly the flat view. */
  public static final double MIN_ELEVATION = 22, MAX_ELEVATION = 80;
  /** This view's camera height (degrees), the player's choice for the session. */
  private double elevation = Math.max(MIN_ELEVATION, Math.min(MAX_ELEVATION, ELEVATION));
  public double elevation() { return elevation; }
  /** Raises or lowers the camera; true if it moved. The board picture is redrawn for it: at once at low resolution, then
   *  sharp on the workers. */
  public boolean setElevation(double deg) {
    double e = Math.max(MIN_ELEVATION, Math.min(MAX_ELEVATION, deg));
    if (Math.abs(e - elevation) < 1e-9) return false;
    elevation = e; return true;
  }
  /** The camera's distance from the board's centre, in board widths (more: flatter perspective). */
  public static double DISTANCE = Double.parseDouble(System.getProperty("ccue.tilt.distance", "1.45"));

  /** Board units → tilt units (row-major 3x3) and back. */
  private final double[] H = new double[9], Hinv = new double[9];
  private double bw, bh, tw, th, top;
  private Object camKey;
  private double piece = 40;
  /** A piece's size in board units (from {@link #setup}). */
  public double piece() { return piece; }

  /**
   * Sets the camera for a board of bw x bh units; {@code headroom}: tilt units above the far edge (for the far blocks);
   * {@code piece}: a piece's size in board units (a hex's radius), the size {@link ProjectingGraphics} cuts flat pictures to.
   */
  public void setup(double bw, double bh, double headroom, double piece) {
    Object k = Arrays.asList(bw, bh, headroom, elevation, DISTANCE);
    this.piece = piece;
    if (k.equals(camKey)) return;
    camKey = k; this.bw = bw; this.bh = bh;
    double el = Math.toRadians(elevation), D = DISTANCE * Math.max(bw, bh);
    double tx = bw / 2, ty = bh / 2 + bh * 0.02;
    double cx = tx, cy = ty + D * Math.cos(el), cz = D * Math.sin(el);
    double[] f = { tx - cx, ty - cy, -cz }; double fn = Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
    for (int i = 0; i < 3; i++) f[i] /= fn;
    double[] r = { 1, 0, 0 };
    double[] up = { r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0] };
    if (up[2] < 0) for (int i = 0; i < 3; i++) up[i] = -up[i];
    // for a point (x, y, 0): d = (x - cx, y - cy, -cz); screen = (r.d / f.d, -up.d / f.d)
    double[] M = {
      r[0], r[1], -(r[0] * cx + r[1] * cy + r[2] * cz),
      -up[0], -up[1], (up[0] * cx + up[1] * cy + up[2] * cz),
      f[0], f[1], -(f[0] * cx + f[1] * cy + f[2] * cz) };
    double minx = 1e18, maxx = -1e18, miny = 1e18, maxy = -1e18;
    for (double[] c : new double[][] { { 0, 0 }, { bw, 0 }, { bw, bh }, { 0, bh } }) {
      double[] p = apply(M, c[0], c[1]);
      minx = Math.min(minx, p[0]); maxx = Math.max(maxx, p[0]); miny = Math.min(miny, p[1]); maxy = Math.max(maxy, p[1]);
    }
    double k0 = bw / (maxx - minx);
    top = headroom;
    double[] A = { k0, 0, -k0 * minx, 0, k0, -k0 * miny + headroom, 0, 0, 1 };
    double[] P = mul(A, M);
    System.arraycopy(P, 0, H, 0, 9);
    System.arraycopy(inv(P), 0, Hinv, 0, 9);
    tw = bw; th = k0 * (maxy - miny) + headroom;
    warpKey = null;   // the picture no longer fits this camera: replaced at the next paint (paintBoard)
  }
  /** The tilted board's size in tilt units (what the game's canvas fits to the window). */
  public double width() { return tw; }
  public double height() { return th; }

  public Point2D toTilt(double x, double y) { double[] p = apply(H, x, y); return new Point2D.Double(p[0], p[1]); }
  public Point2D toBoard(double x, double y) { double[] p = apply(Hinv, x, y); return new Point2D.Double(p[0], p[1]); }
  public double[] matrix() { return H; }
  /** How many tilt units one board unit across is, at this board point (the size pieces are drawn at there). */
  public double scaleAt(double x, double y) {
    double[] a = apply(H, x - 1, y), b = apply(H, x + 1, y);
    return Math.hypot(b[0] - a[0], b[1] - a[1]) / 2;
  }
  /** Board units → tilt units, upright at {@code a}: placed and sized as the board is there, but not foreshortened. */
  public AffineTransform upright(Point2D a) {
    Point2D t = toTilt(a.getX(), a.getY()); double k = scaleAt(a.getX(), a.getY());
    AffineTransform at = AffineTransform.getTranslateInstance(t.getX(), t.getY());
    at.scale(k, k); at.translate(-a.getX(), -a.getY());
    return at;
  }
  /** A point on the upright picture drawn at {@code a}, back in board units (for clicks on a piece). */
  public Point2D toBoardUpright(double tx, double ty, Point2D a) {
    Point2D t = toTilt(a.getX(), a.getY()); double k = scaleAt(a.getX(), a.getY());
    return new Point2D.Double(a.getX() + (tx - t.getX()) / k, a.getY() + (ty - t.getY()) / k);
  }

  // ------------------------------------------------------------------ the board picture

  /** The flat board picture (board units x0..x1, y0..y1 at res pixels per unit), drawn on the event thread. */
  private BufferedImage flat; private Object flatKey; private double fx0, fy0, fres;
  /** The warped picture and where it lies (tilt units), and the key it was made for. */
  private BufferedImage warped; private Rectangle2D warpRect; private Object warpKey;
  private Object pendingKey; private Future<?> pending;
  private int warps, flats;
  private static final ExecutorService LEAD = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "ue-tilt"); t.setDaemon(true); return t; });
  /** Never more than this many pixels in either picture. */
  public static final long MAX_PIXELS = 24_000_000L;

  /**
   * Draws the board into {@code g} (in tilt units). {@code key} is everything the board picture shows that can change
   * (the game's layer key); {@code painter} draws it flat in board units; {@code x0..y1} the board area to cover.
   * {@code repaint} is called on the event thread when a better picture is ready.
   */
  public void paintBoard(Graphics2D g, Object key, Consumer<Graphics2D> painter, double x0, double y0, double x1, double y1,
      Rectangle2D view, Runnable repaint) {
    AffineTransform t = g.getTransform();
    double ps = Math.hypot(t.getScaleX(), t.getShearY());   // device pixels per tilt unit
    if (ps <= 0) return;
    // the flat picture: as sharp as the nearest part of the board needs (its scale is the largest), in steps
    double need = ps * scaleAt(bw / 2, y1);
    double res = Math.max(0.25, Math.min(2.5, Math.ceil(need * 4) / 4));
    while ((x1 - x0) * res * (y1 - y0) * res > MAX_PIXELS && res > 0.25) res -= 0.25;
    Object fk = Arrays.asList(key, x0, y0, x1, y1, res);
    if (flat == null || !fk.equals(flatKey)) {
      int w = (int) Math.ceil((x1 - x0) * res), h = (int) Math.ceil((y1 - y0) * res);
      BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
      Graphics2D ig = im.createGraphics();
      try {
        ig.setRenderingHints(g.getRenderingHints());
        ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        ig.scale(res, res); ig.translate(-x0, -y0);
        painter.accept(ig);
      } finally { ig.dispose(); }
      flat = im; flatKey = fk; fx0 = x0; fy0 = y0; fres = res; flats++;
    }
    // the part of the tilted board to make: what is in view, a quarter more each way, within the board's own outline
    Rectangle2D whole = tiltBounds(x0, y0, x1, y1);
    Rectangle2D want = view.createIntersection(whole);
    if (want.isEmpty()) return;
    double mx = want.getWidth() * 0.25, my = want.getHeight() * 0.25;
    want = new Rectangle2D.Double(want.getX() - mx, want.getY() - my, want.getWidth() + 2 * mx, want.getHeight() + 2 * my).createIntersection(whole);
    Object wk = Arrays.asList(fk, camKey, ps);
    boolean fresh = warped != null && wk.equals(warpKey) && warpRect.contains(view.createIntersection(whole));
    if (!fresh) {
      double pss = ps;
      while (want.getWidth() * pss * want.getHeight() * pss > MAX_PIXELS) pss *= 0.8;
      Job job = new Job(flat, fx0, fy0, fres, Hinv.clone(), want, pss, wk);
      if (warped == null || !camKey.equals(warpCam)) {
        // no picture for this camera yet: one now, so the board is never missing or drawn for another camera. The first
        // of a game sharp; after a change of camera angle (each wheel step) a quick one at under half the resolution,
        // the sharp one following from the workers
        boolean quick = warped != null;
        Job now = quick ? new Job(flat, fx0, fy0, fres, Hinv.clone(), want, pss * 0.4, Arrays.asList(fk, camKey, "quick")) : job;
        now.run(); accept(now);
        if (quick) { pendingKey = wk; if (pending != null) pending.cancel(false);
          pending = LEAD.submit(() -> { job.run(); if (job.out != null) SwingUtilities.invokeLater(() -> { if (wk.equals(pendingKey)) { accept(job); repaint.run(); } }); }); }
      }
      else if (!wk.equals(pendingKey) || pending == null || pending.isDone()) {
        if (pending != null) pending.cancel(false);
        pendingKey = wk;
        pending = LEAD.submit(() -> { job.run(); if (job.out != null) SwingUtilities.invokeLater(() -> { if (wk.equals(pendingKey)) { accept(job); repaint.run(); } }); });
      }
    }
    // the picture, in tilt units
    Graphics2D d = (Graphics2D) g.create();
    try {
      Rectangle2D r = warpRect;
      double k = r.getWidth() * ps / warped.getWidth();   // device pixels per picture pixel: 1 once the warp is fresh
      if (Math.abs(k - 1) < 0.01) {   // one picture pixel to one screen pixel, at a whole pixel: the quick path
        Point2D o = t.transform(new Point2D.Double(r.getX(), r.getY()), null);
        d.setTransform(AffineTransform.getTranslateInstance(Math.round(o.getX()), Math.round(o.getY())));
        d.drawImage(warped, 0, 0, null);
      } else {   // a zoom or a pan under way: the last picture, scaled, until the new one is ready
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform at = AffineTransform.getTranslateInstance(r.getX(), r.getY());
        at.scale(r.getWidth() / warped.getWidth(), r.getHeight() / warped.getHeight());
        d.drawImage(warped, at, null);
      }
    } finally { d.dispose(); }
  }
  private void accept(Job j) { if (j.out == null) return; warped = j.out; warpRect = j.rect; warpKey = j.key; warpCam = j.key instanceof List ? ((List<?>) j.key).get(1) : null; warps++; }
  /** The camera the picture was made for. */
  private Object warpCam;
  /** The board area's outline, tilted, as a box in tilt units. */
  public Rectangle2D tiltBounds(double x0, double y0, double x1, double y1) {
    double minx = 1e18, maxx = -1e18, miny = 1e18, maxy = -1e18;
    for (double[] c : new double[][] { { x0, y0 }, { x1, y0 }, { x1, y1 }, { x0, y1 } }) {
      double[] p = apply(H, c[0], c[1]);
      minx = Math.min(minx, p[0]); maxx = Math.max(maxx, p[0]); miny = Math.min(miny, p[1]); maxy = Math.max(maxy, p[1]);
    }
    return new Rectangle2D.Double(minx, miny, maxx - minx, maxy - miny);
  }
  public int warps() { return warps; }
  public int flats() { return flats; }
  /** Forget both pictures (a new game, the art reloaded). */
  public void forget() { flat = null; flatKey = null; warped = null; warpKey = null; warpCam = null; pendingKey = null; }

  /** One warp: the flat picture into the tilted one, row bands on the shared workers (one per core). */
  private static final class Job implements Runnable {
    final int[] src; final int sw, sh; final double sx0, sy0, sres; final double[] hi; final Rectangle2D rect; final double ps; final Object key;
    BufferedImage out;
    Job(BufferedImage flat, double sx0, double sy0, double sres, double[] hi, Rectangle2D rect, double ps, Object key) {
      this.src = ((DataBufferInt) flat.getRaster().getDataBuffer()).getData(); this.sw = flat.getWidth(); this.sh = flat.getHeight();
      this.sx0 = sx0; this.sy0 = sy0; this.sres = sres; this.hi = hi; this.rect = rect; this.ps = ps; this.key = key;
    }
    @Override public void run() {
      int w = Math.max(1, (int) Math.ceil(rect.getWidth() * ps)), h = Math.max(1, (int) Math.ceil(rect.getHeight() * ps));
      BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
      int[] dst = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
      int bands = Math.min(h, ccue.engine.Workers.SIZE * 2), per = (h + bands - 1) / bands;
      List<Future<?>> fs = new ArrayList<>();
      for (int b = 0; b < bands; b++) {
        int r0 = b * per, r1 = Math.min(h, r0 + per);
        if (SwingUtilities.isEventDispatchThread() || r0 >= r1) { rows(dst, w, r0, r1); continue; }
        fs.add(ccue.engine.Workers.pool().submit(() -> rows(dst, w, r0, r1)));
      }
      try { for (Future<?> f : fs) f.get(); } catch (Exception e) { return; }
      out = im;
    }
    void rows(int[] dst, int w, int r0, int r1) {
      double ox = rect.getX(), oy = rect.getY();
      for (int j = r0; j < r1; j++) {
        double ty = oy + (j + 0.5) / ps;
        for (int i = 0; i < w; i++) {
          double tx = ox + (i + 0.5) / ps;
          double z = hi[6] * tx + hi[7] * ty + hi[8];
          double bx = (hi[0] * tx + hi[1] * ty + hi[2]) / z, by = (hi[3] * tx + hi[4] * ty + hi[5]) / z;
          dst[j * w + i] = sample((bx - sx0) * sres - 0.5, (by - sy0) * sres - 0.5);
        }
      }
    }
    /** Bilinear, premultiplied. */
    int sample(double x, double y) {
      if (x < -1 || y < -1 || x >= sw || y >= sh) return 0;
      int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
      double fx = x - x0, fy = y - y0;
      int c00 = px(x0, y0), c10 = px(x0 + 1, y0), c01 = px(x0, y0 + 1), c11 = px(x0 + 1, y0 + 1);
      int r = 0;
      for (int s = 0; s < 32; s += 8) {
        double a = ((c00 >>> s) & 255) * (1 - fx) + ((c10 >>> s) & 255) * fx, b = ((c01 >>> s) & 255) * (1 - fx) + ((c11 >>> s) & 255) * fx;
        r |= ((int) (a * (1 - fy) + b * fy + 0.5) & 255) << s;
      }
      return r;
    }
    int px(int x, int y) { return x < 0 || y < 0 || x >= sw || y >= sh ? 0 : src[y * sw + x]; }
  }

  // ------------------------------------------------------------------ 3x3 helpers

  public static double[] apply(double[] m, double x, double y) {
    double z = m[6] * x + m[7] * y + m[8];
    return new double[] { (m[0] * x + m[1] * y + m[2]) / z, (m[3] * x + m[4] * y + m[5]) / z };
  }
  public static double[] mul(double[] a, double[] b) {
    double[] c = new double[9];
    for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) { double s = 0; for (int k = 0; k < 3; k++) s += a[i * 3 + k] * b[k * 3 + j]; c[i * 3 + j] = s; }
    return c;
  }
  public static double[] inv(double[] m) {
    double a = m[0], b = m[1], c = m[2], d = m[3], e = m[4], f = m[5], g = m[6], h = m[7], i = m[8];
    double A = e * i - f * h, B = -(d * i - f * g), C = d * h - e * g;
    double det = a * A + b * B + c * C;
    return new double[] { A / det, -(b * i - c * h) / det, (b * f - c * e) / det, B / det, (a * i - c * g) / det, -(a * f - c * d) / det, C / det, -(a * h - b * g) / det, (a * e - b * d) / det };
  }
  @Override public String toString() { return "TiltView" + Objects.toString(camKey); }
}
