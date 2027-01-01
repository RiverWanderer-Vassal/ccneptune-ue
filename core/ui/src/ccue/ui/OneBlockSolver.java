package ccue.ui;
import java.awt.*; import java.awt.geom.*; import java.awt.image.BufferedImage; import java.util.*;
final class OneBlockSolver {
  static final double S = 6, HEX = 54, RC = HEX / Math.sqrt(3);
  static final Area HEXA; static { Path2D h = new Path2D.Double(); for (int k = 0; k < 6; k++) { double a = Math.toRadians(60 * k - 90); if (k == 0) h.moveTo(RC * Math.cos(a), RC * Math.sin(a)); else h.lineTo(RC * Math.cos(a), RC * Math.sin(a)); } h.closePath(); HEXA = new Area(h); }
  static Path2D shape(double x, double y, double w, double h, double d) {   // face + top + side, depth up and right
    Path2D s = new Path2D.Double(); s.moveTo(x - w / 2, y + h / 2); s.lineTo(x - w / 2, y - h / 2); s.lineTo(x - w / 2 + d, y - h / 2 - d); s.lineTo(x + w / 2 + d, y - h / 2 - d); s.lineTo(x + w / 2 + d, y + h / 2 - d); s.lineTo(x + w / 2, y + h / 2); s.closePath(); return s;
  }
  static double area(Area a) { double s = 0, x0 = 0, y0 = 0, px = 0, py = 0; double[] c = new double[6];
    for (PathIterator it = a.getPathIterator(null, 0.01); !it.isDone(); it.next()) { int t = it.currentSegment(c);
      if (t == PathIterator.SEG_MOVETO) { x0 = px = c[0]; y0 = py = c[1]; } else if (t == PathIterator.SEG_LINETO) { s += px * c[1] - c[0] * py; px = c[0]; py = c[1]; } else if (t == PathIterator.SEG_CLOSE) { s += px * y0 - x0 * py; px = x0; py = y0; } }
    return Math.abs(s) / 2; }
  static final Map<String, double[]> OUT = new HashMap<>();
  /** {area outside the hex mm², least margin of any corner (negative: over)} */
  static double[] out(double x, double y, double w, double h, double d) {
    return OUT.computeIfAbsent(x + "," + y + "," + w + "," + h, k -> {
      Area a = new Area(shape(x, y, w, h, d)); a.subtract(HEXA);
      double m = 1e9; double[][] v = { { x - w / 2, y + h / 2 }, { x - w / 2, y - h / 2 }, { x - w / 2 + d, y - h / 2 - d }, { x + w / 2 + d, y - h / 2 - d }, { x + w / 2 + d, y + h / 2 - d }, { x + w / 2, y + h / 2 } };
      for (double[] p : v) m = Math.min(m, PieceSizes.margin(p[0], p[1]));
      return new double[] { area(a), m }; });
  }
  static double ov(double ax, double ay, double aw, double ah, double bx, double by, double bw, double bh) { return PieceSizes.overlap(ax, ay, aw, ah, bx, by, bw, bh); }
  /** {ux, uy, lx, ly, shows, out, margin} */
  static java.util.List<double[]> solve(PieceSizes.Kind u, PieceSizes.Kind l) { return solve(u, l, false); }
  static java.util.List<double[]> solve(PieceSizes.Kind u, PieceSizes.Kind l, boolean paper) {
    double uw = w(u), uh = h(u), ud = d(u), lw = w(l), lh = h(l), ld = d(l);
    java.util.List<double[]> c = new ArrayList<>();
    for (double ux = -16; ux <= 12; ux += 0.5) for (double uy = -12; uy <= 18; uy += 0.5) {
      double[] ou = out(ux, uy, uw, uh, ud); if (ou[1] < -3) continue;
      {   // the Leader: a standard reveal at his right, a standard set-back (one block-depth) behind
        double lx = ux + uw / 2 + REVEAL - lw / 2, ly = uy + uh / 2 - (setBack(ud) + BEHIND) - lh / 2;
        double o = ov(lx, ly, lw, lh, ux, uy, uw, uh); if (o == 0) continue;
        double sh = 1 - o / (lw * lh); 
        double[] ol = out(lx, ly, lw, lh, ld); if (ol[1] < -3) continue;
        double po = 0, pm = 1e9;
        if (paper) { double[] pc = paperAt(ux, uy, uw, uh); Area pa = paperAll(pc[0], pc[1]); Area x = new Area(pa); x.subtract(HEXA); po = area(x);
          Rectangle2D b = pa.getBounds2D(); pm = Math.min(Math.min(PieceSizes.margin(b.getMinX() + 2, b.getMaxY()), PieceSizes.margin(b.getMaxX() - 2, b.getMaxY())), Math.min(PieceSizes.margin(b.getMinX(), b.getCenterY()), PieceSizes.margin(b.getMaxX(), b.getCenterY()))); if (pm < -3) continue; }
        c.add(new double[] { ux, uy, lx, ly, Math.round(sh * 100) / 100.0, Math.round((ou[0] + ol[0] + po) * 10) / 10.0, Math.min(Math.min(ou[1], ol[1]), pm) });
      }
    }
    c.sort(Comparator.<double[]>comparingDouble(k -> k[6] >= 1 ? 0 : k[5] + 0.001).thenComparingDouble(k -> -k[6]));
    return c;
  }
  /** the marker laid flat: most showing (to 5%), then highest; never over a block in front of it; inside by 1 mm */
  static final double PD = 19.05, PT = 1.0;
  /** One block's drawn depth: up and to the right at 30 degrees, half as long as the block is deep. */
  static final double ONE_KX = 0.5 * Math.cos(Math.toRadians(30)), ONE_KY = 0.5 * Math.sin(Math.toRadians(30));
  static double KX = ONE_KX, KY = ONE_KY, FX = Math.sqrt(1 + KX * KX);
  /** CCN's round Paper Strength counter, laid flat at the unit's lower left, its far edge under the block's foot (as CCN draws it) */
  static double[] paperAt(double ux, double uy, double uw, double uh) { double r = PD / 2; return new double[] { ux - uw / 2 + r * FX + 0.2, uy + uh / 2 + r * KY * 0.6 }; }
  static Shape paperTop(double cx, double cy) { return new Ellipse2D.Double(cx - PD / 2, cy - PD / 2, PD, PD); }
  static Area paperAll(double cx, double cy) { return new Area(paperTop(cx, cy)); }
  /** a round counter laid flat (Paper Strength, Iconic +1): where all of it shows, lowest first, centred; inside the hex
   *  by 1 mm; never over a block in front of it nor the marker */
  static double[] flatPlace(double[] p, PieceSizes.Kind u, PieceSizes.Kind l, double[] m, double mkr) {
    Area avoid = m == null ? null : new Area(mshape(m[0], m[1], mkr, MD));
    double[] cs = clearSpot(p, u, l, (x, y) -> paperAll(x, y), GAP, false, avoid); if (cs != null) return cs;
    java.util.List<double[]> all = new ArrayList<>(); double top = 0;
    for (double cx = -27; cx <= 27; cx += 0.5) for (double cy = -RC; cy <= RC; cy += 0.5) {
      Area me = paperAll(cx, cy); Area x = new Area(me); x.subtract(HEXA); if (area(x) > 0.01) continue;
      double base = cy + PD / 2; Area vis = new Area(me); boolean bad = false;
      for (int k = 0; k < 2 && !bad; k++) { PieceSizes.Kind q = k == 0 ? u : l; double bx = p[2 * k], by = p[2 * k + 1];
        Area b = new Area(shape(bx, by, w(q), h(q), d(q)));
        if (by + h(q) / 2 < base) { b.intersect(me); bad = !b.isEmpty(); } else vis.subtract(b); }
      if (!bad && m != null) { Area b = new Area(mshape(m[0], m[1], mkr, MD)); b.intersect(me); bad = !b.isEmpty(); }
      if (bad) continue;
      double v = area(vis) / area(me); all.add(new double[] { cx, cy, v }); top = Math.max(top, v);
    }
    if (all.isEmpty()) return null;
    double ymax = -1e9; for (double[] q : all) if (q[2] >= top - 0.03) ymax = Math.max(ymax, q[1]);
    double sx = 0, n = 0; for (double[] q : all) if (q[2] >= top - 0.03 && q[1] >= ymax - 1) { sx += q[0]; n++; } sx /= n;
    double[] best = null; double bd = 1e18; for (double[] q : all) if (q[2] >= top - 0.03 && q[1] >= ymax - 1 && Math.abs(q[0] - sx) < bd) { bd = Math.abs(q[0] - sx); best = q; }
    return best;
  }
  static double[] withRound(double[] p, PieceSizes.Kind u, PieceSizes.Kind l, double[] m) { boolean o = ROUND; ROUND = true; double[] r = flatPlace(p, u, l, m, PD); ROUND = o; return r; }
  static final double GAP = 1.5;   // a marker stands this clear of the blocks (Mark, 1 Jan 2027: it may cross the hex edge for it)
  /** a spot GAP clear of both blocks (and of another marker), least area outside the hex (corner at most 3 mm over), then
   *  highest (top) or lowest, then centred; null if none */
  static double[] clearSpot(double[] p, PieceSizes.Kind u, PieceSizes.Kind l, java.util.function.BiFunction<Double, Double, Area> at, double grow, boolean top, Area avoid) {
    java.util.List<double[]> all = new ArrayList<>(); double least = 1e18;
    Area blocks = new Area(shape(p[0], p[1], w(u), h(u), d(u))); blocks.add(new Area(shape(p[2], p[3], w(l), h(l), d(l)))); if (avoid != null) blocks.add(avoid);
    for (double cx = -30; cx <= 30; cx += 1) for (double cy = -RC - 3; cy <= RC + 3; cy += 1) {
      Area me = at.apply(cx, cy); Rectangle2D b = me.getBounds2D();
      double cm = Math.min(Math.min(PieceSizes.margin(b.getMinX(), b.getMinY()), PieceSizes.margin(b.getMaxX(), b.getMinY())), Math.min(PieceSizes.margin(b.getMinX(), b.getMaxY()), PieceSizes.margin(b.getMaxX(), b.getMaxY())));
      if (cm < -4) continue;
      Area g = new Area(AffineTransform.getTranslateInstance(-grow, -grow).createTransformedShape(me)); g.add(new Area(AffineTransform.getTranslateInstance(grow, grow).createTransformedShape(me)));
      g.add(new Area(AffineTransform.getTranslateInstance(-grow, grow).createTransformedShape(me))); g.add(new Area(AffineTransform.getTranslateInstance(grow, -grow).createTransformedShape(me)));
      g.intersect(blocks); if (!g.isEmpty()) continue;
      Area o = new Area(me); o.subtract(HEXA); double out = Math.round(area(o));
      all.add(new double[] { cx, cy, 1.0, out }); least = Math.min(least, out);
    }
    if (all.isEmpty()) return null;
    double edge = top ? 1e9 : -1e9; for (double[] q : all) if (q[3] <= least) edge = top ? Math.min(edge, q[1]) : Math.max(edge, q[1]);
    double sx = 0, n = 0; for (double[] q : all) if (q[3] <= least && Math.abs(q[1] - edge) <= 1) { sx += q[0]; n++; } sx /= n;
    double[] best = null; double bd = 1e18; for (double[] q : all) if (q[3] <= least && Math.abs(q[1] - edge) <= 1 && Math.abs(q[0] - sx) < bd) { bd = Math.abs(q[0] - sx); best = q; }
    return best;
  }
  static final double BEHIND = 1.0;
  /** Labels: how far the Leader is set back behind his unit, as far as in One block (the labels have no depth). */
  static final double LABEL_SET_BACK = 3.5;
  /** The Labels view's Leader reveal: 13.5 mm cannot fit the large labels (Mark approved 21:48, labels sheet). */
  static final double LABEL_REVEAL = 8;
  /** The search's sizes: One block's (blocks with depth), or the Labels view's (flat labels, no depth). Only the table
   *  writers switch it ({@link OneBlockLayout#main}, {@link LabelLayout#main}); games only read the tables. */
  static boolean LABELS;
  static void labels(boolean on) {
    LABELS = on; KX = on ? 0 : ONE_KX; KY = on ? 1 : ONE_KY; FX = Math.sqrt(1 + KX * KX); REVEAL = on ? LABEL_REVEAL : 13.5;
    OneBlockTilt.C = on ? 1 : Math.sin(Math.toRadians(45));
  }
  static double w(PieceSizes.Kind k) { return LABELS ? k.labelW() : k.oneW(); }
  static double h(PieceSizes.Kind k) { return LABELS ? k.labelH() : k.oneH(); }
  static double d(PieceSizes.Kind k) { return LABELS ? 0 : k.oneD(); }
  static double setBack(double ud) { return LABELS ? LABEL_SET_BACK : ud; }   // the Leader stands this far behind his unit's back face (Mark, 1 Jan 2027)
  /** a flat counter in front of its unit (pass 0), or anywhere (pass 1) */
  static boolean front(double[] p, PieceSizes.Kind u, double[] f, int pass) { return f != null && (pass > 0 || f[1] >= p[1] + h(u) / 2 - 2); }
  static double REVEAL = 13.5;   // the Leader shows this far beyond his unit's right side
  static final double MD = 0.0;   // counters face-on in the flat view (Mark 14:23)
  static boolean ROUND = false;   // the marker is a round counter (Battalion Mass)
  static Shape mshapeR(double x, double y, double d, double t) { boolean o = ROUND; ROUND = true; Shape s = mshape(x, y, d, t); ROUND = o; return s; }
  static Shape mshape(double x, double y, double d, double t) {
    if (!ROUND) return shape(x, y, d, d, t);
    Area a = new Area(new Ellipse2D.Double(x - d / 2, y - d / 2, d, d)); a.add(new Area(new Ellipse2D.Double(x - d / 2 + t, y - d / 2 - t, d, d)));
    Path2D q = new Path2D.Double(); q.moveTo(x - d / 2 * Math.sqrt(.5), y - d / 2 * Math.sqrt(.5)); q.lineTo(x - d / 2 * Math.sqrt(.5) + t, y - d / 2 * Math.sqrt(.5) - t); q.lineTo(x + d / 2 * Math.sqrt(.5) + t, y + d / 2 * Math.sqrt(.5) - t); q.lineTo(x + d / 2 * Math.sqrt(.5), y + d / 2 * Math.sqrt(.5)); q.closePath(); a.add(new Area(q)); return a; }   // a counter's thickness, drawn like a block's depth
  /** the marker laid flat (a thin counter): where the most of it shows, centred in the spots that show that much;
   *  never over a block in front of it; inside the hex by 1 mm */
  static double[] marker(double[] p, PieceSizes.Kind u, PieceSizes.Kind l, double mk) {
    final boolean rd = ROUND; double[] cs = clearSpot(p, u, l, (x, y) -> { boolean o = ROUND; ROUND = rd; Area a = new Area(mshape(x, y, mk, MD)); ROUND = o; return a; }, GAP, true, null);
    if (cs != null) return cs;
    java.util.List<double[]> all = new ArrayList<>(); double top = 0;
    for (double mx = -27; mx <= 27; mx += 0.5) for (double my = -RC; my <= RC; my += 0.5) {
      if (PieceSizes.boxMargin(mx, my, mk + MD, mk + MD, 0) < 1.0) continue;
      Area me = new Area(mshape(mx, my, mk, MD)), a = new Area(me); boolean bad = false;
      for (int k = 0; k < 2 && !bad; k++) { PieceSizes.Kind q = k == 0 ? u : l; double x = p[2 * k], y = p[2 * k + 1];
        Area b = new Area(shape(x, y, w(q), h(q), d(q)));
        if (y + h(q) / 2 < my + mk / 2) { b.intersect(me); bad = !b.isEmpty(); } else a.subtract(b); }
      if (bad) continue;
      double v = area(a) / area(me); all.add(new double[] { mx, my, v }); top = Math.max(top, v);
    }
    double ymin = 1e9; for (double[] q : all) if (q[2] >= top - 0.03) ymin = Math.min(ymin, q[1]);
    java.util.List<double[]> band = new ArrayList<>(); for (double[] q : all) if (q[2] >= top - 0.03 && q[1] <= ymin + 2) band.add(q);
    double sx = 0, sy = 0; for (double[] q : band) { sx += q[0]; sy += q[1]; } sx /= band.size(); sy /= band.size();
    double[] best = null; double bd = 1e18;
    for (double[] q : band) { double dd = (q[0] - sx) * (q[0] - sx) + (q[1] - sy) * (q[1] - sy); if (dd < bd) { bd = dd; best = q; } }
    return best;
  }
}