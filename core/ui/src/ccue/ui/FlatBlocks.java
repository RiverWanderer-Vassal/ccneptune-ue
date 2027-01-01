package ccue.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a hex's pieces stand in the flat multi-block (Blocks) view, for every C&amp;C UE module (Mark, 1 Jan 2027: "the
 * layout model here is core and intended to be used by all CCue modules"; standards "Flat multi-block layout"). The
 * unit's blocks in a single file or two up, spread as far as the hex allows; an attached Leader tucked in behind at the
 * left; a counter or marker (Napoleonics' square or Battalion Mass, Ancients' special unit marker) behind the blocks and
 * the Leader, right of the Leader and raised as far as the hex allows; Ancients' base block (Baggage Wagon, Wagon
 * Laager) under the unit, which closes up to stand on it. Any mix not listed takes the nearest rule (Mark 15:53).
 *
 * <p>Game-free: the pieces' sizes come in the {@link Ask}, the spacing in a {@link Spec}, one per game; which arm stands
 * two up is the game's. Places are millimetres from the hex's centre, x to the right, y towards the player (down the
 * screen), each the centre of the piece's whole picture (its face and its drawn depth). Hexes have a corner at the top
 * and bottom (flat sides left and right), as on every C&amp;C board. Pure arithmetic, cached per mix: drawing stays the
 * game's.
 */
public final class FlatBlocks {

  /** One game's spacing. The defaults are Napoleonics' (2026 rule book, 54 mm hex, 8 mm blocks drawn 30 degrees up). */
  public static final class Spec {
    /** The hex across its flats, and the clear ground kept inside its edge when blocks spread (mm). */
    public double hexMm = 54, fitMarginMm = 1.0;
    /** One step from a block to the one behind it: these mm plus these shares of the block's picture width and height. */
    public double stepXmm = 10 / 2.0 * Math.cos(Math.toRadians(30)), stepYmm = 10 / 2.0 * Math.sin(Math.toRadians(30));
    public double stepXshare = 0, stepYshare = 0;
    /** The most the step is multiplied by (foot, mounted); with {@link #fit} it comes down by 0.05 until the unit's
     *  pictures are all inside the hex, never below 1 (Mark, 2 Dec 2026: "spaced more liberally within the hex"). */
    public double kMax = 2.2, kMaxMounted = 2.2;
    /** Search down from kMax for the widest spread that fits the hex; false: kMax (or {@link #kFileByN}) as given. */
    public boolean fit = true;
    /** A single file (not a war machine): the spread for n blocks (index n), used as given; null: searched. */
    public double[] kFileByN = null;
    /** A mounted single file: each rear block this much further right at full spread, less as the spread closes (mm). */
    public double mountedMoreMm = 0;
    /** Two up: each rear row this much further right (mm). */
    public double rowMoreMm = 0;
    /** Two up: the step multiplied by these (across, up), before the spread. */
    public double twoUpKx = 1, twoUpKy = 1;
    /** Two up: the second file stands this far right of the first: the face width plus these mm plus this share of the
     *  picture's width. */
    public double twoUpGapMm = 0, twoUpGapShare = 0, twoUpGapFace = 1;
    /** Two up foot: the whole formation this far right (mm); mounted two up stands balanced across the hex instead (its
     *  overhang the same into both side hexes; Mark 17:31). */
    public double footShiftMm = 0;
    /** On a base block the unit closes up to stand on it (Mark 17:48): a file's spread, two up's step share and gap. */
    public double baseFileK = 0.95, baseTwoUpK = 0.8, baseTwoUpGapShare = 0.9;
    /** An attached Leader's picture centre from the formation: two up, at the back left where another block would stand,
     *  less these shares of a block's picture (across, up); a single file, above the front block and left of the rest. */
    public double leaderTwoUpX = 0.45, leaderTwoUpY = 0.18, leaderFileX = 0.15, leaderFileY = 0.38;
    /** The Leader follows the blocks' spread (false: it keeps the plain step's place). */
    public boolean leaderFollowsSpread = true;
    /** The Leader's place takes the second file this share of the picture's width away (NaN: where the blocks' is). */
    public double leaderGapShare = Double.NaN;
    /** The counter or marker's size (mm) and where it stands with a Leader: right of and up from his picture's centre in
     *  these multiples of {@link #markerRefMm}; clear of his block by {@link #markerClearMm} on a base block. */
    public double markerMm = 11, markerRight = 1.8, markerUp = 0.35, markerRefMm = 11, markerClearMm = 1.5;
    /** The marker keeps this far inside the hex's edge (mm). */
    public double markerMarginMm = 1.0;
    /** A marker that starts outside the hex comes in from its right side first (false: it stays where it starts). */
    public boolean markerPullIn = true;
    /** Centre the whole group (blocks, Leader, base block) in the hex (Mark 17:41, Ancients: "make use of available space"). */
    public boolean centreGroup = false;
    /** Ancients' base block: its face, its drawn edge (mm), how far its face's bottom edge stands in front of the front
     *  blocks' feet ({@link #baseFeetMm} plus 3 mm), the extra for foot of 4 blocks or fewer (Mark 18:06), its face's
     *  centre right of the formation's centre, and its face's bottom edge when alone; a Leader alone stands this far left
     *  and back and the block this far right (Mark 18:07). */
    public double baseW = 26, baseD = 21, baseEdgeMm = 2.92, baseFeetMm = 9, baseSmallFootMm = 5, baseDxMm = -1.54, baseAloneFrontMm = 3.07;
    public double baseLeaderAloneX = -7, baseLeaderAloneY = -7, baseLeaderAloneDx = 6;
    /** A marked unit on a base block with no Leader stands this much lower, so its marker shows (Mark 18:35). */
    public double markedDropMm = 4;
    /** Off (NaN), or the share of a marker that must show (Mark 18:35: "the unit should shift down to reveal more of the
     *  marker"): a marked hex whose marker is hidden more than this moves its blocks and Leader down and left, by up to
     *  {@link #markerShiftMaxMm}, keeping them as far inside the hex as before; where no such move shows it, the marker
     *  takes the nearest spot inside the hex where it shows (below or left of a Leader behind a mounted file). Asked by
     *  Medieval, 1 Jan 2027. */
    public double markerShowShare = Double.NaN;
    public double markerShiftMaxMm = 6;
  }

  /** One hex's pieces. Sizes in mm; a piece's picture is its face plus its drawn depth. */
  public static final class Ask {
    /** The unit's blocks (1 to 6; 0: no unit), its block picture's width and height, its face width, the clear mm round
     *  the block in its picture, and the depth drawn right of the face (mm). */
    public int n; public double picW, picH, faceW, clear, sideX;
    /** Two files side by side; a mounted arm (cavalry, chariots, elephants); a war machine (1 + 1, never closed up). */
    public boolean twoUp, mounted, warMachine;
    /** An attached Leader's picture width and height (0: none). */
    public double leaderW, leaderH;
    /** A counter or marker stands behind the unit. */
    public boolean marker;
    /** A base block is in the hex. */
    public boolean base;
    String key() {
      return n + "|" + r(picW) + "x" + r(picH) + "|" + r(faceW) + "|" + r(clear) + "|" + r(sideX) + (twoUp ? "t" : "") + (mounted ? "m" : "") + (warMachine ? "w" : "")
          + "|L" + r(leaderW) + "x" + r(leaderH) + (marker ? "M" : "") + (base ? "B" : "");
    }
    private static long r(double v) { return Math.round(v * 100); }
  }

  /** Where everything stands (mm from the hex's centre, picture centres). Don't change the arrays: they are cached. */
  public static final class Layout {
    /** The unit's blocks, back block first (the drawing order); in each two-up row, left then right. */
    public double[][] blocks = new double[0][];
    /** The attached Leader's picture centre, or null. */
    public double[] leader;
    /** The counter or marker's centre, or null. Drawn first: behind the Leader and the blocks (Mark 17:32). */
    public double[] marker;
    /** The base block's face: left, top, width, height; its drawn edge goes right and down from it (the v4.3 module's
     *  flat picture, Mark 18:01); or null. Drawn before everything else in the hex. */
    public double[] base;
    /** The spread used. */
    public double k;
  }

  public final Spec spec;
  public FlatBlocks(Spec spec) { this.spec = spec; }
  private final Map<String, Layout> cache = new ConcurrentHashMap<>();

  private double rr() { return spec.hexMm / Math.sqrt(3); }

  /** Whether a box (centre, half sizes) lies inside the hex less a margin. */
  public boolean inside(double cx, double cy, double hw, double hh, double margin) {
    double rr = rr() - margin / Math.cos(Math.PI / 6), half = rr * Math.cos(Math.PI / 6);
    for (double x : new double[] { cx - hw, cx + hw }) for (double y : new double[] { cy - hh, cy + hh })
      if (Math.abs(x) > half + 1e-9 || Math.abs(x) / Math.sqrt(3) + Math.abs(y) > rr + 1e-9) return false;
    return true;
  }

  /** The hex's layout for this mix (cached). */
  public Layout solve(Ask a) { return cache.computeIfAbsent(a.key(), k0 -> compute(a)); }

  private Layout compute(Ask a) {
    Layout out = new Layout();
    boolean leader = a.leaderW > 0;
    if (a.n <= 0) {   // no unit: a Leader alone, with or without a base block
      if (leader && a.base) {
        out.leader = new double[] { spec.baseLeaderAloneX, spec.baseLeaderAloneY };
        double front = 13 + spec.baseFeetMm - 4;   // the face's bottom edge
        out.base = new double[] { spec.baseLeaderAloneDx - spec.baseW / 2, front - spec.baseD, spec.baseW, spec.baseD };
      } else if (a.base) {
        out.base = new double[] { -spec.baseW / 2, spec.baseAloneFrontMm - spec.baseD, spec.baseW, spec.baseD };
      } else if (leader) out.leader = new double[] { 0, 0 };
      return out;
    }
    int n = Math.max(1, Math.min(a.n, 6));
    double k = spread(a, n);
    out.k = k;
    out.blocks = formation(a, n, k);
    if (leader) out.leader = leaderSpot(a, n, spec.leaderFollowsSpread ? k : 1);
    double dy = 0;
    if (spec.centreGroup) {
      double[] c = groupCentre(a, out);
      double drop = a.base && !leader && a.marker ? spec.markedDropMm : 0;
      for (double[] o : out.blocks) { o[0] -= c[0]; o[1] -= c[1] - drop; }
      if (out.leader != null) { out.leader[0] -= c[0]; out.leader[1] -= c[1] - drop; }
      dy = drop;
    }
    if (a.base) {
      double maxY = -1e9, minX = 1e9, maxX = -1e9;
      for (double[] o : out.blocks) maxY = Math.max(maxY, o[1]);
      for (double[] o : out.blocks) { minX = Math.min(minX, o[0] - a.picW / 2); maxX = Math.max(maxX, o[0] + a.picW / 2); }
      double front = maxY + a.picH / 2 + spec.baseFeetMm + 3 + smallFoot(a);
      double cx = (minX + maxX) / 2 + spec.baseDxMm;
      out.base = new double[] { cx - spec.baseW / 2, front - spec.baseD, spec.baseW, spec.baseD };
    }
    if (a.marker) out.marker = markerSpot(a, out, dy);
    if (a.marker && !Double.isNaN(spec.markerShowShare) && shows(a, out, out.marker, spec.markerMm) < spec.markerShowShare) reveal(a, out);
    return out;
  }

  /** How far a piece of this half size at (cx, cy) reaches past the hex's edge (mm; 0 or less: inside). */
  private double over(double cx, double cy, double hw, double hh) {
    double rr = rr(), half = rr * Math.cos(Math.PI / 6), o = -1e9;
    for (double x : new double[] { cx - hw, cx + hw }) for (double y : new double[] { cy - hh, cy + hh })
      o = Math.max(o, Math.max(Math.abs(x) - half, (Math.abs(x) / Math.sqrt(3) + Math.abs(y) - rr) * Math.cos(Math.PI / 6)));
    return o;
  }
  /** True when, moved by (sx, sy), no block and not the Leader reaches further past the hex's edge than it stood (each
   *  piece measured on its own: a Leader already over the edge gives the blocks no leave to follow him). */
  private boolean noFurtherOut(Ask a, Layout l, double sx, double sy) {
    for (double[] b : l.blocks) if (over(b[0] + sx, b[1] + sy, a.picW / 2, a.picH / 2) > Math.max(0, over(b[0], b[1], a.picW / 2, a.picH / 2)) + 1e-9) return false;
    return l.leader == null || over(l.leader[0] + sx, l.leader[1] + sy, a.leaderW / 2, a.leaderH / 2) <= Math.max(0, over(l.leader[0], l.leader[1], a.leaderW / 2, a.leaderH / 2)) + 1e-9;
  }

  /** The share of a marker at m that shows past the blocks' and the Leader's pictures (drawn over it). */
  double shows(Ask a, Layout l, double[] m, double sizeMm) { return shows(a, l, m, sizeMm, 0, 0); }
  private double shows(Ask a, Layout l, double[] m, double sizeMm, double sx, double sy) {
    int n = 12, seen = 0; double h = sizeMm / 2;
    for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
      double x = m[0] - h + (i + 0.5) * sizeMm / n, y = m[1] - h + (j + 0.5) * sizeMm / n; boolean hid = false;
      for (double[] b : l.blocks) if (Math.abs(x - b[0] - sx) < a.picW / 2 && Math.abs(y - b[1] - sy) < a.picH / 2) { hid = true; break; }
      if (!hid && l.leader != null && Math.abs(x - l.leader[0] - sx) < a.leaderW / 2 && Math.abs(y - l.leader[1] - sy) < a.leaderH / 2) hid = true;
      if (!hid) seen++;
    }
    return seen / (double) (n * n);
  }

  /** Shows a hidden marker ({@link Spec#markerShowShare}): the smallest move of the group down and left, no further out
   *  of the hex than it stood, that shows it where it is; else the marker's nearest spot in the hex where it shows,
   *  with the group as small a move as that needs. Nothing changes when neither shows it. */
  private void reveal(Ask a, Layout l) {
    double sz = spec.markerMm, half = sz / 2, share = spec.markerShowShare;
    double[] m0 = l.marker, best = null; double bestCost = 1e18;
    List<double[]> spots = new ArrayList<>(); spots.add(m0);
    for (double x = -spec.hexMm / 2; x <= spec.hexMm / 2; x += 1) for (double y = -spec.hexMm / 2; y <= spec.hexMm / 2; y += 1)
      if (inside(x, y, half, half, spec.markerMarginMm)) spots.add(new double[] { x, y });
    for (double sy = 0; sy <= spec.markerShiftMaxMm + 1e-9; sy += 0.5) for (double sx = 0; sx >= -spec.markerShiftMaxMm - 1e-9; sx -= 0.5) {
      double move = Math.hypot(sx, sy); if (move >= bestCost) continue;
      if (!noFurtherOut(a, l, sx, sy)) continue;
      for (double[] m : spots) {
        double cost = move + (m == m0 ? 0 : 3 + 0.7 * Math.hypot(m[0] - m0[0], m[1] - m0[1]));   // the usual spot first
        if (cost >= bestCost || shows(a, l, m, sz, sx, sy) < share) continue;
        bestCost = cost; best = new double[] { sx, sy, m[0], m[1] };
      }
    }
    if (best == null) return;
    for (double[] b : l.blocks) { b[0] += best[0]; b[1] += best[1]; }
    if (l.leader != null) { l.leader[0] += best[0]; l.leader[1] += best[1]; }
    if (l.base != null) { l.base[0] += best[0]; l.base[1] += best[1]; }
    l.marker = new double[] { best[2], best[3] };
  }

  private double smallFoot(Ask a) { return !a.mounted && !a.warMachine && a.n <= 4 ? spec.baseSmallFootMm : 0; }

  /** How far apart the blocks stand: the widest spread that keeps every picture in the hex (or the Spec's as given). */
  double spread(Ask a, int n) {
    boolean file = !a.twoUp;
    if (file && !a.warMachine && spec.kFileByN != null) return spec.kFileByN[Math.min(n, spec.kFileByN.length - 1)];
    double max = file && a.mounted ? spec.kMaxMounted : spec.kMax;
    if (!spec.fit) return max;
    double hw = a.picW / 2 - a.clear, hh = a.picH / 2 - a.clear;
    for (double k = max; k > 1; k -= 0.05) {
      boolean in = true;
      for (double[] o : formation(a, n, k)) if (!inside(o[0], o[1], hw, hh, spec.fitMarginMm)) { in = false; break; }
      if (in) return k;
    }
    return 1;
  }

  /** The blocks' picture centres for a spread k, back block first. */
  double[][] formation(Ask a, int n, double k) {
    double dx = (spec.stepXmm + spec.stepXshare * a.picW) * k, dy = (spec.stepYmm + spec.stepYshare * a.picH) * k;
    boolean close = a.base && !a.warMachine;
    if (a.twoUp && n >= 2) {
      double m = close ? spec.baseTwoUpK : 1;
      if (!a.warMachine) { dx *= spec.twoUpKx * m; dy *= spec.twoUpKy * m; }
      dx += spec.rowMoreMm;
      int deep = (n + 1) / 2;
      double gap = a.base ? a.picW * spec.baseTwoUpGapShare : a.faceW * spec.twoUpGapFace + spec.twoUpGapMm + spec.twoUpGapShare * a.picW;
      double cx = (gap + (deep - 1) * dx) / 2 - (a.mounted ? -a.sideX / 2 : spec.footShiftMm), cy = -(deep - 1) * dy / 2;
      List<double[]> l = new ArrayList<>();
      for (int r = deep - 1; r >= 0; r--) for (int c = 0; c < 2; c++) { if (r * 2 + c >= n) continue; l.add(new double[] { c * gap + r * dx - cx, -r * dy - cy }); }
      return l.toArray(new double[0][]);
    }
    if (close) { double b = spec.baseFileK / k; dx *= b; dy *= b; }
    else if (a.mounted && !a.warMachine) dx += spec.mountedMoreMm * k / Math.max(spec.kMaxMounted, 1e-9);
    double[][] f = new double[n][];
    for (int i = 0; i < n; i++) { int j = n - 1 - i; f[i] = new double[] { (j - (n - 1) / 2.0) * dx, -(j - (n - 1) / 2.0) * dy }; }
    return f;
  }

  /** The attached Leader's picture centre: tucked in behind the unit, his top showing. */
  double[] leaderSpot(Ask a, int n, double k) {
    double dx = (spec.stepXmm + spec.stepXshare * a.picW) * k, dy = (spec.stepYmm + spec.stepYshare * a.picH) * k;
    if (a.twoUp && n >= 2) {
      if (spec.leaderFollowsSpread) { dx += spec.rowMoreMm; }
      int deep = (n + 1) / 2;
      double gap = !Double.isNaN(spec.leaderGapShare) ? a.picW * spec.leaderGapShare : a.faceW * spec.twoUpGapFace + spec.twoUpGapMm + spec.twoUpGapShare * a.picW;
      double cx = (gap + (deep - 1) * dx) / 2 + (a.mounted ? a.sideX / 2 : 0), cy = -(deep - 1) * dy / 2;
      return new double[] { deep * dx - cx - a.picW * spec.leaderTwoUpX, -deep * dy - cy - a.picH * spec.leaderTwoUpY };
    }
    return new double[] { -(n - 1) / 2.0 * dx - a.picW * spec.leaderFileX, -(n - 1) / 2.0 * dy - a.picH * spec.leaderFileY };
  }

  /** The centre of everything's bounding box (the base block's strip in front included). */
  double[] groupCentre(Ask a, Layout l) {
    double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
    for (double[] o : l.blocks) { x0 = Math.min(x0, o[0] - a.picW / 2); x1 = Math.max(x1, o[0] + a.picW / 2); y0 = Math.min(y0, o[1] - a.picH / 2); y1 = Math.max(y1, o[1] + a.picH / 2); }
    if (l.leader != null) { double[] o = l.leader; x0 = Math.min(x0, o[0] - a.leaderW / 2); x1 = Math.max(x1, o[0] + a.leaderW / 2); y0 = Math.min(y0, o[1] - a.leaderH / 2); y1 = Math.max(y1, o[1] + a.leaderH / 2); }
    if (a.base) y1 += spec.baseFeetMm + 3 + smallFoot(a) + 3;
    return new double[] { (x0 + x1) / 2, (y0 + y1) / 2 };
  }

  /** The counter or marker: right of the Leader (or the rear blocks), pulled in from the hex's right side, then raised as
   *  far as the hex allows; on a base block with a Leader, just clear of his block instead. */
  double[] markerSpot(Ask a, Layout l, double drop) { return markerSpot(a, l, drop, spec.markerMm); }

  /** Where a counter or marker of this size stands with this layout (mm from the hex's centre): as {@link Layout#marker},
   *  for a game whose counters differ in size (Napoleonics' square and Battalion Mass counters). */
  public double[] markerNear(Ask a, Layout l, double sizeMm) {
    double drop = spec.centreGroup && a.base && l.leader == null && a.marker ? spec.markedDropMm : 0;
    return markerSpot(a, l, drop, sizeMm);
  }

  double[] markerSpot(Ask a, Layout l, double drop, double sizeMm) {
    double half = sizeMm / 2, ref = spec.markerRefMm, cx, cy;
    if (l.leader != null) { cx = l.leader[0] + ref * spec.markerRight; cy = l.leader[1] - ref * spec.markerUp; }
    else { double[] b = l.blocks[0]; cx = b[0] + a.picW * 0.45; cy = b[1] - a.picH * 0.45; }
    if (a.base && l.leader != null) return new double[] { l.leader[0] + a.leaderW / 2 + spec.markerClearMm + half, cy - 2 };   // the group stands high: beside him, clear of his block (Mark 18:36)
    while (spec.markerPullIn && !inside(cx, cy, half, half, spec.markerMarginMm) && cx > 0) cx -= 0.1;
    for (double ny = cy - 0.1; inside(cx, ny, half, half, spec.markerMarginMm); ny -= 0.1) cy = ny;
    return new double[] { cx, cy - drop };
  }
}
