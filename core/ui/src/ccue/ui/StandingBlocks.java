package ccue.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Blocks standing on the tilted battlefield, as on the back of the GMT box (Napoleonics 0.1.416 to 0.1.429, Mark, 18 Dec
 * 2026; standards "Blocks stand on the ground of their hex"): every block's front-face foot stands on the ground of its
 * own hex, the whole unit inside that hex; rear blocks show a strip of their face and label beside the block in front;
 * an attached Leader stands on his own block behind the unit; each block casts a crisp shadow up and to the right,
 * drawn just before the block, so it falls a little on the block behind. Tilted views only: no shadow in flat views.
 *
 * <p>Game-free: sizes, gaps, the block pictures' geometry and the shadow are a {@link Spec}, one per game; which arm
 * stands two up, how far a file spreads and how much more of each rear block shows are the game's, passed to
 * {@link #ground}. Hexes have a corner at the top and bottom (flat sides left and right), as on every C&amp;C board.
 *
 * <p>Ground places are millimetres from the hex's centre, x to the right, y towards the player, back rows first (the
 * drawing order). {@link #standOn} turns one into where the block's picture is drawn in the hex's upright graphics
 * (core {@link TiltView}).
 */
public final class StandingBlocks {

  /**
   * One game's blocks. The defaults are Napoleonics' (the 2026 rule book's 54 mm hex, 8 mm deep blocks, pictures drawn
   * at 5 px a millimetre in a cabinet projection 30 degrees up). Set the fields before the first use.
   *
   * <p>A block picture is its face plus {@link #padW} across and {@link #padH} up: {@link #clear} px clear on the left,
   * top and bottom, the block's depth ({@link #depthX} across, {@link #depthY} up) drawn right of and above the face.
   * Flat art with no side face: depthX = depthY = 0.
   */
  public static final class Spec {
    /** The hex's corner radius (board units). */
    public double hexR = 75;
    /** Board units to the millimetre (a C&amp;C hex is 54 mm across the flats). */
    public double unitsPerMm = 2 * 75 * Math.cos(Math.PI / 6) / 54;
    /** The block pictures' pixels to the millimetre. */
    public double pxPerMm = 5;
    /** A block's depth, front to back (mm). */
    public double depthMm = 8;
    /** The depth as the pictures draw it: across and up (art px). */
    public double depthX = 8 / 2.0 * Math.cos(Math.toRadians(30)) * 5, depthY = 8 / 2.0 * Math.sin(Math.toRadians(30)) * 5;
    /** Clear px round the block in its picture, and the picture's width and height beyond the face (art px). */
    public int clear = 1, padW = 20, padH = 12;
    /** An attached Leader's block width (mm). */
    public double leaderMm = 22;
    /** Two up: ground between the two files; a block and the one behind it (mm). */
    public double fileGap = 5.0, rowGap = 3.0;
    /** A single file: each block behind stands this share of its width to the right of the one in front. */
    public double shift = 0.28;
    /** Ground kept clear inside the hex's edge (mm). */
    public double marginMm = 1.5;
    /** Two up: how much of each rear block's face and label shows beside the block in front (mm). */
    public double rearShow = 2.5;
    /** The shadow: direction in the picture (degrees up from the right), reach per unit of block height, blur (mm),
     *  alpha (0 to 255) and colour. */
    public double shadowAngle = 42, shadowLength = 0.45, shadowBlurMm = 0.5;
    public int shadowAlpha = 165;
    public Color shadowColor = new Color(18, 22, 8);
    /** Shadows drawn at all. */
    public boolean shadows = true;
    /** A mounted single file (cavalry, chariots, elephants; {@link #mountedFile}): this much more of each rear block's
     *  face shows beside the one in front (mm; Napoleonics' cavalry, Mark 18 Dec 2026: "about 2mm"). */
    public double fileMore = 2.0;
    /** A mounted single file: up to this many times the usual strip, in echelon, as far as the hex allows (Napoleonics'
     *  cavalry, Mark 18 Dec 2026: "quadruple the gap at least"). */
    public double fileSpread = 4;
    /** A Leader's standard tucked in beside a file ({@link #standardFoot}): this share of the medal's width lies over the
     *  second block (Mark, 30 Dec 2026: "it can overlap the second block a little"). */
    public double standardTuck = 0.25;
    /** A standard's staff stands at least this far inside the hex's side (mm). */
    public double standardEdgeMm = 2.5;

    /** The side face's reach right of the face (mm). */
    public double sideMm() { return depthX / pxPerMm; }
    /** A picture's face width (art px). */
    public int faceWidth(BufferedImage im) { return im.getWidth() - padW; }
    /** A picture's face width (mm). */
    public double faceMm(BufferedImage im) { return faceWidth(im) / pxPerMm; }
  }

  public final Spec spec;
  public StandingBlocks(Spec spec) { this.spec = spec; }

  private final Map<String, double[][]> cache = new ConcurrentHashMap<>();
  private final Map<BufferedImage, Object[]> shadows = Collections.synchronizedMap(new WeakHashMap<>());

  /** This Leader's block width (mm) while a with-Leader-width call runs; NaN: the spec's (the widest Leader). */
  private double leaderNow = Double.NaN;
  private double lw() { return Double.isNaN(leaderNow) ? spec.leaderMm : leaderNow; }
  /** As {@link #ground(int, boolean, double, boolean, double, double)} for a Leader block leaderMm wide, so a smaller
   *  Leader (Samurai Battles' 16 mm foot Leader) stands as close in to his unit as a big one (Mark, 30 Dec 2026:
   *  "smaller leader blocks (CCSB foot leader) can be a little closer into their hex"). */
  public double[][] ground(int n0, boolean twoUp, double w, boolean leader, double more, double spread, double leaderMm) {
    double was = leaderNow; leaderNow = leaderMm;
    try { return ground(n0, twoUp, w, leader, more, spread); } finally { leaderNow = was; }
  }
  /** {@link #mountedFile(int, double, boolean)} for a Leader block leaderMm wide. */
  public double[][] mountedFile(int n, double w, boolean leaderBlock, double leaderMm) {
    double was = leaderNow; leaderNow = leaderMm;
    try { return mountedFile(n, w, leaderBlock); } finally { leaderNow = was; }
  }
  /** {@link #leaderBeside(double[][], int, double)} for a Leader block leaderMm wide. */
  public boolean leaderBeside(double[][] ground, int n, double w, double leaderMm) {
    double was = leaderNow; leaderNow = leaderMm;
    try { return leaderBeside(ground, n, w); } finally { leaderNow = was; }
  }
  /** {@link #standBack(double[][], double, int)} for Leader blocks leaderMm wide. */
  public double[][] standBack(double[][] ground, double w, int n, double leaderMm) {
    double was = leaderNow; leaderNow = leaderMm;
    try { return standBack(ground, w, n); } finally { leaderNow = was; }
  }
  /**
   * The unit's blocks on the ground of its hex: each block's front-face foot, back rows first (the caller must not
   * change the arrays: they are cached).
   *
   * @param n0     blocks (1 to 6)
   * @param twoUp  two files side by side (Napoleonics: infantry; cavalry of 5 or 6)
   * @param w      a block's face width (mm)
   * @param leader one more place, last, for an attached Leader's block behind the unit
   * @param more   a single file: this much more of each rear block's face shows beside the one in front (mm)
   * @param spread a single file: up to this many times the usual strip shows, in echelon, as far as the hex allows;
   *               the front blocks then pass across the Leader's front (1 = the plain file)
   */
  public double[][] ground(int n0, boolean twoUp, double w, boolean leader, double more, double spread) {
    final int n = Math.max(1, Math.min(n0, 6));
    String key = n + (twoUp ? "t" : "f") + Math.round(w * 10) + (leader ? "L" + Math.round(lw() * 10) : "") + "m" + Math.round(more * 10) + "s" + Math.round(spread * 10);
    if (!twoUp && spread > 1) { double[][] c = cache.get(key); if (c == null) cache.put(key, c = spreadFile(n, w, leader, more, spread)); return c; }
    return cache.computeIfAbsent(key, k0 -> {
      final double R = spec.hexR, side = spec.sideMm(), depth = spec.depthMm, lw = lw();
      double rr = R - spec.marginMm * spec.unitsPerMm / Math.cos(Math.PI / 6), half = rr * Math.cos(Math.PI / 6);
      double[][] best = null;
      for (double k = 1; k >= -0.95; k -= 0.05) {
        double kk = Math.max(k, 0), show = k >= 0 ? spec.rearShow : spec.rearShow * (1 + k);   // close up the rows first, then the strip
        double back = depth + spec.rowGap * kk;
        double right = twoUp ? side + show : side + (spec.shift * w - side + more) * (k >= 0 ? 1 : Math.max(1 + k, 0.2));
        double fileGap = twoUp ? Math.max(spec.fileGap * Math.max(kk, 0.6), right + 1) : 0;
        List<double[]> l = new ArrayList<>(); List<Double> wd = new ArrayList<>();
        int deep = twoUp ? (n + 1) / 2 : n;
        for (int r = deep - 1; r >= 0; r--)
          for (int c = 0; c < (twoUp ? 2 : 1); c++) {
            if ((twoUp ? r * 2 + c : r) >= n) continue;
            l.add(new double[] { c * (w + fileGap) + r * right, -r * back }); wd.add(w);
          }
        // an attached Leader: two up, behind the files at the left; a single file, at the back beside the last block,
        // the blocks in front of him reaching left across his front
        int lr = Math.max(n - 1, 1);
        if (leader) { l.add(twoUp ? new double[] { -w * 0.15 + deep * right, -deep * back } : new double[] { (lr == n - 1 ? lr * right : 0) - w / 2 - lw / 2 - 1.5, -lr * back }); wd.add(lw); }
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
        for (int i = 0; i < l.size(); i++) { double[] o = l.get(i); double ww = wd.get(i); x0 = Math.min(x0, o[0] - ww / 2); x1 = Math.max(x1, o[0] + ww / 2 + side); y0 = Math.min(y0, o[1] - depth); y1 = Math.max(y1, o[1]); }
        double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        for (double[] o : l) { o[0] -= cx; o[1] -= cy; }
        boolean in = true;
        for (int i = 0; i < l.size() && in; i++) if (!inHex(l.get(i), wd.get(i), 0, rr, half)) in = false;
        best = l.toArray(new double[0][]);
        if (in) break;
      }
      return best;
    });
  }

  /**
   * A mounted single file on the ground of its hex, at the core spacing (Mark, 30 Dec 2026: "the spacing of the blocks
   * should be core. See CCN for an established standard"): each rear block shows {@link Spec#fileMore} more than the
   * plain strip, in echelon up to {@link Spec#fileSpread} times it, as Napoleonics' cavalry. Where the hex is too small
   * for that even step to show more than the plain file would (Ancients' and Medieval's hexes against their blocks), and
   * no Leader's block takes a place, each block stands as far right of the one in front as the hex allows instead:
   * never meaner than the plain file. For 1 to 4 blocks (Napoleonics stands 5 or 6 cavalry two up).
   *
   * @param leaderBlock an attached Leader's block stands behind the unit (Look.BLOCK); false for a Leader shown as a
   *                    standard, which takes no place on the ground ({@link #standardFoot}), or none
   */
  public double[][] mountedFile(int n, double w, boolean leaderBlock) {
    double[][] e = ground(n, false, w, leaderBlock, spec.fileMore, spec.fileSpread);
    if (leaderBlock || n < 2 || spec.fileSpread <= 1) return e;
    double plain = step(ground(n, false, w, false, 0, 1), n);
    return step(e, n) + 1e-6 >= plain ? e : ground(n, false, w, false, spec.fileMore, 1);
  }

  /** The smallest step right from a block to the one behind it, among the first n places. */
  static double step(double[][] g, int n) {
    double s = 1e9; for (int i = 1; i < Math.min(n, g.length); i++) s = Math.min(s, g[i - 1][0] - g[i][0]);
    return n < 2 ? 0 : s;
  }

  /**
   * Where an attached Leader's standard stands beside a single file (mm from the hex's centre), taking no block's place:
   * tucked in just in front of the file's second block, {@link Spec#standardTuck} of the medal over that block's left edge, so
   * the front block passes in front of its staff (Mark, 30 Dec 2026: "leader pennant could be lower into the hex ... make
   * use of space available within the hex"; "tuck the pennant in closer to the unit blocks it can overlap the second
   * block a little"; for every module that shows Leaders as standards). A unit of one block: on the open ground just
   * left of it, as near the front as fits. The staff keeps {@link Spec#standardEdgeMm} inside the hex's side.
   *
   * A single file only: for two files (foot) keep his place behind them ({@link #ground} with leader = true and
   * {@link LeaderMark#stand} above their tops); here the second block would be the front row's left one.
   * @param gr   the unit's ground (back rows first, as {@link #ground} gives it) with no Leader place
   * @param n    the unit's blocks in gr
   * @param w    a block's face width (mm)
   * @param diaMm the medal's diameter (mm; {@link LeaderMark#medal}(w, true))
   */
  public double[] standardFoot(double[][] gr, int n, double w, double diaMm) {
    double rr = (spec.hexR - spec.marginMm * spec.unitsPerMm / Math.cos(Math.PI / 6)) / spec.unitsPerMm, half = rr * Math.cos(Math.PI / 6), sq3 = Math.sqrt(3);
    double left = 1e9, frontY = -1e9;
    for (int k = 0; k < n; k++) { left = Math.min(left, gr[k][0] - w / 2); frontY = Math.max(frontY, gr[k][1]); }
    if (n >= 2) {
      double[] sec = gr[n - 2];
      double x = Math.max(sec[0] - w / 2 - diaMm * (0.5 - spec.standardTuck), -half + spec.standardEdgeMm), y = sec[1] + 0.5;
      while (Math.abs(x) / sq3 + Math.abs(y) > rr && y > -rr) y -= 0.5;
      return new double[] { x, y };
    }
    double x = Math.max(left - 1.5, -half + spec.standardEdgeMm);
    for (double y = frontY; y > -rr; y -= 0.5) {   // the frontmost open ground at x: not under the block, inside the hex
      if (Math.abs(x) / sq3 + Math.abs(y) > rr) continue;
      boolean under = false;
      for (int k = 0; k < n && !under; k++) { double[] o = gr[k]; under = x > o[0] - w / 2 - 1 && x < o[0] + w / 2 + spec.sideMm() + 1 && y > o[1] - spec.depthMm - 1 && y < o[1] + 1; }
      if (!under) return new double[] { x, y };
    }
    return new double[] { x, -rr * 0.5 };
  }

  /**
   * The standard of a Leader attached to a unit, tilted: {foot x, foot y (in the hex's upright graphics), medal
   * diameter, the highest top of the blocks in front of the foot that the medal would cover (NaN: none), the foot's
   * ground y (mm)}. Draw it with {@link LeaderMark#stand}(foot x, foot y, diameter, top) and {@link LeaderMark#standard},
   * just before the first of the unit's blocks whose ground y is greater than the foot's (so the blocks in front pass
   * in front of its staff).
   *
   * @param gr the unit's ground with no Leader place; n its blocks; w a block's face width (mm); im the unit's block
   *           picture and sc its scale, as passed to {@link #standOn}
   */
  public double[] standardAt(TiltView tilt, Point2D uprightAt, Point2D hex, double[][] gr, int n, double w, BufferedImage im, double sc) {
    double[] f = standardFoot(gr, n, w, LeaderMark.medal(w, true));
    double[] fs = standOn(tilt, uprightAt, hex, f, im, sc);
    double fx = fs[0] - (im.getWidth() / 2.0 - spec.clear - spec.faceWidth(im) / 2.0) * fs[2], fy = fs[1] + (im.getHeight() / 2.0 - spec.clear) * fs[2];
    double dia = LeaderMark.medal(spec.faceWidth(im) * fs[2], true), top = Double.NaN, m0 = fx - dia / 2 - 2, m1 = fx + dia / 2 + 2;
    for (int k = 0; k < n; k++) {
      if (gr[k][1] <= f[1]) continue;   // behind the staff
      double[] bs = standOn(tilt, uprightAt, hex, gr[k], im, sc);
      double bl = bs[0] - im.getWidth() * bs[2] / 2, br = bs[0] + im.getWidth() * bs[2] / 2;
      if (br < m0 || bl > m1) continue;   // clear of the medal
      double t = bs[1] - im.getHeight() * bs[2] / 2; if (Double.isNaN(top) || t < top) top = t;
    }
    return new double[] { fx, fy, dia, top, f[1] };
  }

  /** The drawn corners of a block (its side face and top included) at foot o, moved dy back, lie inside the hex. */
  private boolean inHex(double[] o, double ww, double dy, double rr, double half) {
    double side = spec.sideMm(), u = spec.unitsPerMm, sq3 = Math.sqrt(3);
    for (double x : new double[] { o[0] - ww / 2, o[0] + ww / 2 }) for (double y : new double[] { o[1] + dy - spec.depthMm, o[1] + dy }) {
      double bx = (x + (y < o[1] + dy || x > o[0] ? side : 0)) * u, by = y * u;
      if (Math.abs(bx) > half || Math.abs(bx) / sq3 + Math.abs(by) > rr) return false;
    }
    return true;
  }

  /** A single file in echelon: each block behind as far right of the one in front as the hex allows (up to spread
   *  times the usual strip; 2 to 4 blocks one spacing, a file of 4 with its Leader's), then the rows as near rowGap as
   *  fits; a Leader behind every block he shares ground with, as far left and then as near the front as fits. */
  private double[][] spreadFile(int n, double w, boolean leader, double more, double spread) {
    double side = spec.sideMm(), depth = spec.depthMm, lw = lw(), rMax = side + spread * (spec.shift * w + more - side);
    double gMax = spec.rowGap;
    if (n >= 2 && n < 4) { double[][] four = spreadFile(4, w, true, more, spread); rMax = Math.max(0, four[2][0] - four[3][0]); gMax = Math.max(0, four[3][1] - four[2][1] - depth + 1e-9); }
    for (double r = rMax; r >= 0; r -= 0.5)
      for (double g = gMax; g >= 0; g -= 0.5) {
        double back = depth + g;
        List<double[]> l = new ArrayList<>(); List<Double> wd = new ArrayList<>();
        for (int i = n - 1; i >= 0; i--) { l.add(new double[] { i * r, -i * back }); wd.add(w); }
        if (!leader) { if (centredInHex(l, wd)) return l.toArray(new double[0][]); continue; }
        for (double lx = -40; lx <= 40; lx += 1)
          for (double ly = -depth - 1; ly >= -70; ly -= 1) {   // at least a row back
            boolean clear = true;   // behind every block he shares ground with
            for (double[] o : l) if (Math.abs(o[0] - lx) < (w + lw) / 2 + 1 && ly > o[1] - depth - 1) { clear = false; break; }
            if (!clear) continue;
            List<double[]> l2 = new ArrayList<>(); for (double[] o : l) l2.add(o.clone()); l2.add(new double[] { lx, ly });
            List<Double> wd2 = new ArrayList<>(wd); wd2.add(lw);
            if (centredInHex(l2, wd2)) return l2.toArray(new double[0][]);
          }
      }
    return ground(n, false, w, leader, more, 1);
  }

  /** Centres the footprints on the hex and says whether all lie inside it. */
  private boolean centredInHex(List<double[]> l, List<Double> wd) {
    double side = spec.sideMm(), depth = spec.depthMm;
    double rr = spec.hexR - spec.marginMm * spec.unitsPerMm / Math.cos(Math.PI / 6), half = rr * Math.cos(Math.PI / 6);
    double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
    for (int i = 0; i < l.size(); i++) { double[] o = l.get(i); double ww = wd.get(i); x0 = Math.min(x0, o[0] - ww / 2); x1 = Math.max(x1, o[0] + ww / 2 + side); y0 = Math.min(y0, o[1] - depth); y1 = Math.max(y1, o[1]); }
    double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
    for (double[] o : l) { o[0] -= cx; o[1] -= cy; }
    for (int i = 0; i < l.size(); i++) if (!inHex(l.get(i), wd.get(i), 0, rr, half)) return false;
    return true;
  }

  /** The Leader's place (the last of ground, n blocks before it) shares no width with any block: he stands beside the
   *  unit, nothing in front of him; else he stands behind it (a standard then rises above the blocks, LeaderMark.stand). */
  public boolean leaderBeside(double[][] ground, int n, double w) {
    if (ground.length <= n) return true;
    double[] l = ground[ground.length - 1]; double lw = lw();
    for (int i = 0; i < n; i++) {
      double[] o = ground[i];
      if (o[0] - w / 2 < l[0] + lw / 2 && l[0] - lw / 2 < o[0] + w / 2) return false;   // their faces share width
    }
    return true;
  }

  /**
   * The same places moved as far back in the hex as they fit, leaving the ground in front clear (Napoleonics: for the
   * square counter, which lies there). A copy. The places from index n on are Leader blocks.
   */
  public double[][] standBack(double[][] ground, double w, int n) {
    double rr = spec.hexR - spec.marginMm * spec.unitsPerMm / Math.cos(Math.PI / 6), half = rr * Math.cos(Math.PI / 6), best = 0;
    for (double dy = -0.5; dy >= -20; dy -= 0.5) {
      boolean in = true;
      for (int i = 0; i < ground.length && in; i++) if (!inHex(ground[i], i >= n ? lw() : w, dy, rr, half)) in = false;
      if (!in) break;
      best = dy;
    }
    double[][] out = new double[ground.length][];
    for (int i = 0; i < ground.length; i++) out[i] = new double[] { ground[i][0], ground[i][1] + best };
    return out;
  }

  /**
   * Where a block picture is drawn so that its front face's foot stands on the ground at foot (mm from the hex's
   * centre), in the hex's upright graphics (uprightAt: the board point that graphics stands at): {picture centre x, y,
   * scale}. Further back stands smaller, as the board is there.
   */
  public double[] standOn(TiltView tilt, Point2D uprightAt, Point2D hex, double[] footMm, BufferedImage im, double sc) {
    Point2D f = new Point2D.Double(hex.getX() + footMm[0] * spec.unitsPerMm, hex.getY() + footMm[1] * spec.unitsPerMm);
    Point2D tf = tilt.toTilt(f.getX(), f.getY());
    Point2D l = tilt.toBoardUpright(tf.getX(), tf.getY(), uprightAt);
    double s = sc * tilt.scaleAt(f.getX(), f.getY()) / tilt.scaleAt(uprightAt.getX(), uprightAt.getY());
    double fw = spec.faceWidth(im);
    double left = l.getX() - (spec.clear + fw / 2) * s, top = l.getY() - (im.getHeight() - spec.clear) * s;
    return new double[] { left + im.getWidth() * s / 2, top + im.getHeight() * s / 2, s };
  }

  /** The block picture's shadow on the ground (made once per picture), im's top left at (x, y), scale sc. Draw it just
   *  before the block, tilted views only. */
  public void shadow(Graphics2D g, BufferedImage im, double x, double y, double sc) {
    if (im == null || spec.faceWidth(im) <= 0 || !spec.shadows) return;
    Object[] s = shadows.computeIfAbsent(im, this::makeShadow);
    BufferedImage sh = (BufferedImage) s[0]; double ox = (Double) s[1], oy = (Double) s[2];
    drawArt(g, sh, x + ox * sc, y + oy * sc, sh.getWidth() * sc, sh.getHeight() * sc);
  }

  /** {shadow picture, its left and top against the block picture's (art px)}: the footprint swept along the light. */
  public Object[] makeShadow(BufferedImage im) {
    double fw = spec.faceWidth(im), fh = im.getHeight() - spec.padH, left = spec.clear, foot = im.getHeight() - spec.clear;
    double backX = spec.depthX, backY = spec.depthY;
    double ang = Math.toRadians(spec.shadowAngle), len = spec.shadowLength * fh;
    double offX = len * Math.cos(ang), offY = -len * Math.sin(ang);
    double[][] foot4 = { {left, foot}, {left + fw, foot}, {left + fw + backX, foot - backY}, {left + backX, foot - backY} };
    Area a = new Area();
    for (int i = 0; i < 4; i++) {
      double[] p = foot4[i], q = foot4[(i + 1) % 4];
      Path2D quad = new Path2D.Double(); quad.moveTo(p[0], p[1]); quad.lineTo(q[0], q[1]); quad.lineTo(q[0] + offX, q[1] + offY); quad.lineTo(p[0] + offX, p[1] + offY); quad.closePath();
      a.add(new Area(quad));
    }
    int blur = (int) Math.round(spec.shadowBlurMm * spec.pxPerMm), pad = blur * 2 + 2;
    Rectangle2D bb = a.getBounds2D();
    int w = (int) Math.ceil(bb.getWidth()) + 2 * pad, h = (int) Math.ceil(bb.getHeight()) + 2 * pad;
    BufferedImage m = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = m.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Color c = spec.shadowColor;
    g.translate(pad - bb.getX(), pad - bb.getY()); g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), spec.shadowAlpha)); g.fill(a); g.dispose();
    for (int k = 0; k < 3; k++) m = boxBlur(m, blur / 2);   // three box blurs: near enough a Gaussian
    return new Object[] { m, bb.getX() - pad, bb.getY() - pad };
  }

  /** A box blur of radius r on an ARGB picture (premultiplied: the colour stays even where it fades). */
  public static BufferedImage boxBlur(BufferedImage src, int r) {
    if (r < 1) return src;
    int w = src.getWidth(), h = src.getHeight(); int[] in = src.getRGB(0, 0, w, h, null, 0, w), out = new int[in.length];
    for (int pass = 0; pass < 2; pass++) {
      boolean horiz = pass == 0;
      int lines = horiz ? h : w, len = horiz ? w : h;
      for (int l = 0; l < lines; l++) {
        long sa = 0, sr = 0, sg = 0, sb = 0;
        for (int i = -r; i <= len - 1 + r; i++) {
          if (i + r < len && i + r >= 0) { int c = in[horiz ? l * w + i + r : (i + r) * w + l]; int al = c >>> 24; sa += al; sr += ((c >> 16) & 255) * al; sg += ((c >> 8) & 255) * al; sb += (c & 255) * al; }
          if (i - r - 1 >= 0 && i - r - 1 < len) { int c = in[horiz ? l * w + i - r - 1 : (i - r - 1) * w + l]; int al = c >>> 24; sa -= al; sr -= ((c >> 16) & 255) * al; sg -= ((c >> 8) & 255) * al; sb -= (c & 255) * al; }
          if (i >= 0 && i < len) {
            int al = (int) (sa / (2 * r + 1)); int idx = horiz ? l * w + i : i * w + l;
            out[idx] = sa == 0 ? 0 : (al << 24) | ((int) (sr / sa) << 16) | ((int) (sg / sa) << 8) | (int) (sb / sa);
          }
        }
      }
      if (pass == 0) { int[] t = in; in = out; out = t; }
    }
    BufferedImage d = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); d.setRGB(0, 0, w, h, out, 0, w); return d;
  }

  /** Draws a picture at a position and size given to the sub-pixel (drawImage's int box can cut a block short). */
  public static void drawArt(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    AffineTransform at = new AffineTransform(); at.translate(x, y); at.scale(w / im.getWidth(), h / im.getHeight());
    g.drawImage(im, at, null);
  }
}
