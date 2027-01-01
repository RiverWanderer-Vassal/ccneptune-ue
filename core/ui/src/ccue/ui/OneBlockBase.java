package ccue.ui;
import java.awt.*; import java.awt.geom.*; import java.awt.image.BufferedImage; import java.util.*;
/** Ancients: the Baggage Wagon / Wagon Laager block laid flat (not a unit), with a unit and a Leader standing */
final class OneBlockBase {
  static final double S = 6;
  static double W, H, T;   // the wagon block: chariot/Leader-sized face, horizontal, laid down; T its thickness
  /** top face of the laid-down block, centre (cx, cy) on the ground */
  static Shape top(double cx, double cy) { return new AffineTransform(1, 0, -OneBlockSolver.KX, OneBlockSolver.KY, cx - W / 2 + H / 2 * OneBlockSolver.KX, cy - H / 2 * OneBlockSolver.KY).createTransformedShape(new Rectangle2D.Double(0, 0, W, H)); }
  static Area all(double cx, double cy) { Area a = new Area(top(cx, cy)); a.add(new Area(AffineTransform.getTranslateInstance(0, T).createTransformedShape(top(cx, cy)))); return a; }
  static double nearY(double cy) { return cy + H / 2 * OneBlockSolver.KY; }
  static double outside(double cx, double cy) { Area x = all(cx, cy); x.subtract(OneBlockSolver.HEXA); return OneBlockSolver.area(x); }
  /** most of it showing (to 3%), then least outside the hex, then nearest the centre */
  static double[] visible(double[] p, PieceSizes.Kind u, PieceSizes.Kind l) {
    Area blocks = new Area(); if (p != null) { blocks.add(new Area(OneBlockSolver.shape(p[0], p[1], OneBlockSolver.w(u), OneBlockSolver.h(u), OneBlockSolver.d(u)))); blocks.add(new Area(OneBlockSolver.shape(p[2], p[3], OneBlockSolver.w(l), OneBlockSolver.h(l), OneBlockSolver.d(l)))); }
    java.util.List<double[]> c = new ArrayList<>(); double topv = 0;
    for (double cx = -20; cx <= 20; cx += 1) for (double cy = -RC(); cy <= RC(); cy += 1) {
      double o = outside(cx, cy); if (o > 40) continue;
      Area me = all(cx, cy), v = new Area(me); v.subtract(blocks); double f = OneBlockSolver.area(v) / OneBlockSolver.area(me);
      c.add(new double[] { cx, cy, f, o }); topv = Math.max(topv, f); }
    final double tv = topv; double[] best = null;
    for (double[] q : c) { if (q[2] < tv - 0.03) continue;
      if (best == null || q[3] < best[3] - 0.5 || (Math.abs(q[3] - best[3]) <= 0.5 && q[0] * q[0] + q[1] * q[1] < best[0] * best[0] + best[1] * best[1])) best = q; }
    return best;
  }
  /** the unit and Leader standing ON the laid-down block: the unit's foot across the middle of it; least area outside in all */
  static double[] onTop(PieceSizes.Kind u, PieceSizes.Kind l) {
    double uw = OneBlockSolver.w(u), uh = OneBlockSolver.h(u), ud = OneBlockSolver.d(u), lw = OneBlockSolver.w(l), lh = OneBlockSolver.h(l), ld = OneBlockSolver.d(l); double[] best = null;
    for (double wx = -10; wx <= 10; wx += 0.5) for (double wy = -10; wy <= 22; wy += 0.5) {
      double ow = outside(wx, wy); if (ow > 60) continue;
      double foot = wy + H * OneBlockSolver.KY * 0.15, ux = wx - 3 - (uw + OneBlockSolver.REVEAL) / 2 + uw / 2 + H / 2 * OneBlockSolver.KX * 0.0, uy = foot - uh / 2;
      double lx = ux + uw / 2 + OneBlockSolver.REVEAL - lw / 2, ly = uy + uh / 2 - (OneBlockSolver.setBack(ud) + OneBlockSolver.BEHIND) - lh / 2;
      double[] a = OneBlockSolver.out(ux, uy, uw, uh, ud), b = OneBlockSolver.out(lx, ly, lw, lh, ld); if (Math.min(a[1], b[1]) < -4) continue;
      double o = a[0] + b[0] + ow; if (best == null || o < best[6] - 0.5) best = new double[] { ux, uy, lx, ly, wx, wy, o }; }
    return best;
  }
  /** with the special unit marker: every standing-on-it place, the marker GAP clear of blocks and wagon, behind the unit (base above the unit's foot), least area outside in all */
  static double[] withMarker(PieceSizes.Kind u, PieceSizes.Kind l, double mk) {
    double uw = OneBlockSolver.w(u), uh = OneBlockSolver.h(u), ud = OneBlockSolver.d(u), lw = OneBlockSolver.w(l), lh = OneBlockSolver.h(l), ld = OneBlockSolver.d(l); double[] best = null;
    for (double wx = -10; wx <= 12; wx += 1) for (double wy = 4; wy <= 22; wy += 1) for (double dx = -6; dx <= 4; dx += 2) {
      double ow = outside(wx, wy); if (ow > 60) continue;
      double foot = wy + H * OneBlockSolver.KY * 0.15, ux = wx - 3 - (uw + OneBlockSolver.REVEAL) / 2 + uw / 2 + dx, uy = foot - uh / 2;
      double lx = ux + uw / 2 + OneBlockSolver.REVEAL - lw / 2, ly = uy + uh / 2 - (OneBlockSolver.setBack(ud) + OneBlockSolver.BEHIND) - lh / 2;
      double[] a = OneBlockSolver.out(ux, uy, uw, uh, ud), b = OneBlockSolver.out(lx, ly, lw, lh, ld); if (Math.min(a[1], b[1]) < -4) continue;
      double o = a[0] + b[0] + ow; if (best != null && o >= best[6]) continue;
      double[] p = { ux, uy, lx, ly };
      double[] m = OneBlockSolver.clearSpot(p, u, l, (x, y) -> new Area(OneBlockSolver.mshape(x, y, mk, OneBlockSolver.MD)), OneBlockSolver.GAP, true, all(wx, wy));
      if (m == null || m[1] + mk / 2 > foot - 2) continue;
      double t = o + m[3]; if (best == null || t < best[6] - 0.5) best = new double[] { ux, uy, lx, ly, wx, wy, t, m[0], m[1] }; }
    return best;
  }
  static double RC() { return OneBlockSolver.RC; }
  static Rectangle2D bounds(double[] p, PieceSizes.Kind u, PieceSizes.Kind l, double[] w, double[] m, double mk) {
    Area a = new Area(); if (u != null) a.add(new Area(OneBlockSolver.shape(p[0], p[1], OneBlockSolver.w(u), OneBlockSolver.h(u), OneBlockSolver.d(u)))); if (l != null) a.add(new Area(OneBlockSolver.shape(p[2], p[3], OneBlockSolver.w(l), OneBlockSolver.h(l), OneBlockSolver.d(l))));
    if (w != null) a.add(all(w[0], w[1])); if (m != null) a.add(new Area(OneBlockSolver.mshape(m[0], m[1], mk, OneBlockSolver.MD))); return a.getBounds2D(); }
  static double bout(double x, double y, PieceSizes.Kind k) { return k == null ? 0 : OneBlockSolver.out(x, y, OneBlockSolver.w(k), OneBlockSolver.h(k), OneBlockSolver.d(k))[0]; }
  static double bmar(double x, double y, PieceSizes.Kind k) { return k == null ? 99 : OneBlockSolver.out(x, y, OneBlockSolver.w(k), OneBlockSolver.h(k), OneBlockSolver.d(k))[1]; }
  /** {ux,uy,lx,ly, wx,wy or NaN, mx,my or NaN, outside}: u or l may be null; wagon under the front piece's foot; marker GAP clear, behind the unit unless relaxed */
  static double[] layout(PieceSizes.Kind u, PieceSizes.Kind l, boolean wagon, boolean marker, boolean relaxed, double mk) {
    double[] best = null; double bc = 1e18;
    for (double ax = -16; ax <= 16; ax += 1) for (double ay = -14; ay <= 20; ay += 1) {
      double ux = ax, uy = ay, lx = ax, ly = ay; PieceSizes.Kind f = u != null ? u : l;
      if (u != null && l != null) { lx = ux + OneBlockSolver.w(u) / 2 + OneBlockSolver.REVEAL - OneBlockSolver.w(l) / 2; ly = uy + OneBlockSolver.h(u) / 2 - (OneBlockSolver.setBack(OneBlockSolver.d(u)) + OneBlockSolver.BEHIND) - OneBlockSolver.h(l) / 2; }
      double foot = ay + OneBlockSolver.h(f) / 2;
      if (Math.min(bmar(ux, uy, u), bmar(lx, ly, l)) < -4) continue;
      double o = bout(ux, uy, u) + bout(lx, ly, l); if (o > bc) continue;
      double[] p = { u != null ? ux : lx, u != null ? uy : ly, l != null ? lx : ux, l != null ? ly : uy };
      PieceSizes.Kind pu = u != null ? u : l, pl = l != null ? l : u;
      for (int dxi = 0; dxi < (wagon ? 5 : 1); dxi++) {
        double wx = Double.NaN, wy = Double.NaN, oo = o;
        if (wagon) { double left = ax - OneBlockSolver.w(f) / 2, right = (l != null && u != null) ? lx + OneBlockSolver.w(l) / 2 : ax + OneBlockSolver.w(f) / 2; wx = (left + right) / 2 - 2 + (dxi - 2) * 2; wy = foot - H * OneBlockSolver.KY * 0.15; double ow = outside(wx, wy); if (ow > 60) continue; oo += ow; }
        if (oo > bc) continue;
        double mx = Double.NaN, my = Double.NaN;
        if (marker) { double[] m = OneBlockSolver.clearSpot(p, pu, pl, (x, y) -> new Area(OneBlockSolver.mshape(x, y, mk, OneBlockSolver.MD)), OneBlockSolver.GAP, true, wagon ? all(wx, wy) : null);
          if (relaxed && l != null && (m == null || m[3] > 10 || m[1] + mk / 2 > foot - 2)) { double[] mm = OneBlockSolver.marker(p, pu, pl, mk); if (mm != null && mm[2] >= 0.5) m = new double[] { mm[0], mm[1], 1, 0 }; }
          if (m == null) continue; if (!relaxed && m[1] + mk / 2 > foot - 2) continue; mx = m[0]; my = m[1]; oo += m[3]; }
        Rectangle2D b = bounds(p, u, l, wagon ? new double[] { wx, wy } : null, marker ? new double[] { mx, my } : null, mk);
        double cost = oo + 0.3 * (Math.abs(b.getCenterX()) + Math.abs(b.getCenterY())) + 0.25 * (b.getWidth() + b.getHeight());
        if (cost < bc) { bc = cost; best = new double[] { p[0], p[1], p[2], p[3], wx, wy, mx, my, oo }; }
      }
    }
    return best;
  }
}