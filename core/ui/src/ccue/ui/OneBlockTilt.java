package ccue.ui;
import java.awt.*; import java.awt.geom.*; import java.awt.image.BufferedImage; import java.util.*;
/** The agreed One block layouts on the tilted board (45 degrees): ground compressed by sin(45); blocks stand upright at
 *  their feet; counters and the base block lie on the board and follow its tilt. */
final class OneBlockTilt {
  static final double S = 5.2;
  /** The board's foreshortening: the tilted board's sin(45); 1 for the Labels view's search (a flat board). */
  static double C = Math.sin(Math.toRadians(45));
  static final PieceSizes.Kind L = PieceSizes.Kind.LEADER, F = PieceSizes.Kind.FOOT, M = PieceSizes.Kind.MOUNTED, A = PieceSizes.Kind.WIDE, E = PieceSizes.Kind.LARGE;
  static double mk = PieceSizes.Kind.MARKER.wMm, PD = OneBlockSolver.PD;
  /** pieces for one hex in GROUND coordinates: blocks {kind, x, footY}; counters {x, y, d, round, colour, text}; base {x, nearY} */
  static final class Hex { java.util.List<Object[]> blocks = new ArrayList<>(), counters = new ArrayList<>(); double[] base; String title; }
  static void blk(Hex h, PieceSizes.Kind k, double x, double y, Color c) { h.blocks.add(new Object[] { k, x, y + OneBlockSolver.h(k) / 2, c }); }
  static final Color U = new Color(120, 160, 220), LC = new Color(200, 170, 120), Y = new Color(230, 200, 40);
  static Hex fromLayout(String t, PieceSizes.Kind u, boolean lead, boolean wag, boolean mar, boolean relaxed) {
    OneBlockBase.W = OneBlockSolver.h(L); OneBlockBase.H = OneBlockSolver.w(L); OneBlockBase.T = OneBlockSolver.d(L);
    double[] q = OneBlockBase.layout(u, lead ? L : null, wag, mar, relaxed, mk); Hex h = new Hex(); h.title = t;
    if (u != null) blk(h, u, q[0], q[1], U); if (lead) blk(h, L, q[2], q[3], LC);
    if (mar) h.counters.add(new Object[] { q[6], q[7], mk, false, Y, null });
    if (wag) { PieceSizes.Kind f = u != null ? u : L; double foot = (u != null ? q[1] : q[3]) + OneBlockSolver.h(f) / 2; h.base = new double[] { q[4], foot + 0.35 * OneBlockBase.H }; }
    return h;
  }
  static Hex ccn(String t, int which) { return ccn(t, which, which == 1 ? A : F); }
  /** A unit and its Leader with Napoleonics' counters: 0 square marker + a round counter laid flat (Paper Strength), 1 the
   *  round counter alone, 2 a round marker (Battalion Mass) + a round counter (Iconic +1). */
  static Hex ccn(String t, int which, PieceSizes.Kind u) {
    Hex h = new Hex(); h.title = t;
    java.util.List<double[]> cp = OneBlockSolver.solve(u, L); double[] pp = null, mp = null;
    if (which == 0) { for (int pass = 0; pass < 2 && pp == null; pass++) for (int i = 0; i < Math.min(200, cp.size()) && pp == null; i += (i < 20 ? 1 : 4)) { if (pass == 0 && cp.get(i)[5] > cp.get(0)[5] + 30) continue; double[] mm = OneBlockSolver.marker(cp.get(i), u, L, mk); if ((pass == 0 ? mm[2] >= 1 : mm[2] >= 0.75 - 1e-9) && OneBlockSolver.front(cp.get(i), u, OneBlockSolver.flatPlace(cp.get(i), u, L, mm, mk), pass)) { pp = cp.get(i); mp = mm; break; } } if (pp == null) { pp = cp.get(0); mp = OneBlockSolver.marker(pp, u, L, mk); } }
    if (which == 1) { for (int pass = 0; pass < 2 && pp == null; pass++) for (double[] k : cp) { if (pass == 0 && k[5] > cp.get(0)[5] + 30) continue; if (OneBlockSolver.front(k, u, OneBlockSolver.flatPlace(k, u, L, null, 0), pass)) { pp = k; break; } } }
    if (which == 2) { OneBlockSolver.ROUND = true; for (int pass = 0; pass < 2 && pp == null; pass++) for (int i = 0; i < Math.min(200, cp.size()) && pp == null; i += (i < 20 ? 1 : 4)) { if (pass == 0 && cp.get(i)[5] > cp.get(0)[5] + 30) continue; double[] mm = OneBlockSolver.marker(cp.get(i), u, L, PD); if ((pass == 0 ? mm[2] >= 1 : mm[2] >= 0.7 - 1e-9) && OneBlockSolver.front(cp.get(i), u, OneBlockSolver.withRound(cp.get(i), u, L, mm), pass)) { pp = cp.get(i); mp = mm; break; } } if (pp == null) { pp = cp.get(0); mp = OneBlockSolver.marker(pp, u, L, PD); } OneBlockSolver.ROUND = false; }
    blk(h, u, pp[0], pp[1], U); blk(h, L, pp[2], pp[3], LC);
    if (which == 0) { h.counters.add(new Object[] { mp[0], mp[1], mk, false, Y, null }); double[] fp = OneBlockSolver.flatPlace(pp, u, L, mp, mk); h.counters.add(new Object[] { fp[0], fp[1], PD, true, new Color(235, 228, 205), "PS" }); }
    if (which == 1) { double[] fp = OneBlockSolver.flatPlace(pp, u, L, null, mk); h.counters.add(new Object[] { fp[0], fp[1], PD, true, new Color(235, 228, 205), "PS" }); }
    if (which == 2) { h.counters.add(new Object[] { mp[0], mp[1], PD, true, new Color(235, 235, 235), "BM" }); double[] fp = OneBlockSolver.withRound(pp, u, L, mp); h.counters.add(new Object[] { fp[0], fp[1], PD, true, new Color(0xC02020), "+1" }); }
    return h;
  }
  static Area grow(Shape s, double r) { Area a = new Area(s); for (int k = 0; k < 8; k++) { double t = Math.PI / 4 * k; a.add(new Area(AffineTransform.getTranslateInstance(r * Math.cos(t), r * Math.sin(t)).createTransformedShape(s))); } return a; }
  static Shape cscreen(double x, double y, double d, boolean rd) { Shape s = rd ? new Ellipse2D.Double(x - d / 2, y - d / 2, d, d) : new Rectangle2D.Double(x - d / 2, y - d / 2, d, d); return new AffineTransform(1, 0, 0, C, 0, 0).createTransformedShape(s); }
  static Area bscreen(PieceSizes.Kind k, double x, double foot) { return new Area(OneBlockSolver.shape(x, foot * C - OneBlockSolver.h(k) / 2, OneBlockSolver.w(k), OneBlockSolver.h(k), OneBlockSolver.d(k))); }
  static Rectangle2D bground(PieceSizes.Kind k, double x, double foot, double grow) { return new Rectangle2D.Double(x - OneBlockSolver.w(k) / 2 - grow, foot - OneBlockSolver.d(k) * 2 - grow, OneBlockSolver.w(k) + OneBlockSolver.d(k) + 2 * grow, OneBlockSolver.d(k) * 2 + 2 * grow); }
  static double outG(Shape s) { Area a = new Area(s); a.subtract(OneBlockSolver.HEXA); return OneBlockSolver.area(a); }
  /** tilted: the blocks may step back together; each counter, square marker first, goes where all of it shows on the
   *  board (GAP clear of the blocks' feet and the other counters), least outside the hex, nearest the unit's feet */
  static boolean RELAX;
  static Hex tilted(Hex h0) { RELAX = false; Hex h = tilted1(h0); if (h == null) { RELAX = true; h = tilted1(h0); } return h; }   // null: no tilted place (the nearest mix stands in)
  static Hex tilted1(Hex h0) {
    if (h0.counters.isEmpty() && (!OneBlockSolver.LABELS || h0.base == null)) return h0;
    Hex best = null; double bc = 1e18;
    for (double dy = OneBlockSolver.LABELS ? 8 : 0; dy >= -14; dy -= 2) for (double dx = -6; dx <= 6; dx += 3) {
      Hex h = new Hex(); h.title = h0.title; h.base = h0.base == null ? null : new double[] { h0.base[0] + dx, h0.base[1] + dy };
      double cost = 0; for (Object[] b : h0.blocks) { Object[] nb = b.clone(); nb[1] = (double) b[1] + dx; nb[2] = (double) b[2] + dy; h.blocks.add(nb);
        PieceSizes.Kind k = (PieceSizes.Kind) b[0]; cost += outG(new Rectangle2D.Double((double) nb[1] - OneBlockSolver.w(k) / 2, (double) nb[2] - 1, OneBlockSolver.w(k), 1)) * 3; }   // feet stay in the hex
      if (h.base != null) cost += outG(new Rectangle2D.Double(h.base[0] - OneBlockBase.W / 2, h.base[1] - OneBlockBase.H, OneBlockBase.W, OneBlockBase.H));
      Object[] front = h.blocks.get(0); for (Object[] b : h.blocks) if ((double) b[2] > (double) front[2]) front = b;
      java.util.List<Object[]> done = new ArrayList<>(); boolean fail = false;
      java.util.List<Object[]> order = new ArrayList<>(h0.counters); order.sort((p, q) -> Boolean.compare((boolean) p[3], (boolean) q[3]));   // square first
      for (Object[] c : order) { double d = (double) c[2]; boolean rd = (boolean) c[3]; double[] pick = null; double pc = 1e18;
        for (double x = -26; x <= 26; x += 1) for (double y = -30; y <= 30; y += 1) {
          Shape g = rd ? new Ellipse2D.Double(x - d / 2, y - d / 2, d, d) : new Rectangle2D.Double(x - d / 2, y - d / 2, d, d);
          double o = outG(g); if (o > 20) continue;
          Area me = new Area(g); boolean bad = false;
          for (Object[] b : h.blocks) { Area f = new Area(bground((PieceSizes.Kind) b[0], (double) b[1], (double) b[2], OneBlockSolver.GAP)); f.intersect(me); if (!f.isEmpty()) { bad = true; break; } }
          for (Object[] e : done) { double ed = (double) e[2]; Area f = new Area(new Ellipse2D.Double((double) e[0] - ed / 2 - OneBlockSolver.GAP, (double) e[1] - ed / 2 - OneBlockSolver.GAP, ed + 2 * OneBlockSolver.GAP, ed + 2 * OneBlockSolver.GAP)); f.intersect(me); if (!f.isEmpty()) { bad = true; break; } }
          if (bad) continue;
          Area vis = new Area(cscreen(x, y, d, rd)); double all = OneBlockSolver.area(vis);
          for (Object[] b : h.blocks) if ((double) b[2] > y - d / 2) vis.subtract(bscreen((PieceSizes.Kind) b[0], (double) b[1], (double) b[2]));
          double v = OneBlockSolver.area(vis) / all; if (v < 0.97) continue;
          Area sil = new Area(); for (Object[] bl : h.blocks) sil.add(bscreen((PieceSizes.Kind) bl[0], (double) bl[1], (double) bl[2]));
          Shape cs = cscreen(x, y, d, rd);
          Area g1 = grow(cs, 1.0); g1.intersect(sil); if (!RELAX && !g1.isEmpty()) continue;   // never touching a standing block on screen
          Area g6 = grow(cs, 6.0); g6.intersect(sil); boolean close = !g6.isEmpty();
          double onBase = 0; if (h.base != null) { Area bb = new Area(new Rectangle2D.Double(h.base[0] - OneBlockBase.W / 2, h.base[1] - OneBlockBase.H, OneBlockBase.W, OneBlockBase.H)); bb.intersect(me); onBase = bb.isEmpty() ? 0 : 12; }
          double cc = o * 2 + (close ? 0 : 20) + onBase + 0.4 * y + 0.05 * Math.abs(x - (double) front[1]);   // beside the blocks, as far back as it shows (behind first, as in the flat view)
          if (cc < pc) { pc = cc; pick = new double[] { x, y }; } }
        if (pick == null) { fail = true; break; }
        Object[] nc = c.clone(); nc[0] = pick[0]; nc[1] = pick[1]; done.add(nc); cost += pc; }
      if (fail) continue; h.counters.addAll(done); cost += Math.abs(dy) * 0.8 + Math.abs(dx) * 0.3;
      if (cost < bc) { bc = cost; best = h; } }
    return best;
  }
  static final double LEAN = 0.5;   // the base block leans back half as far as the blocks' side faces (Mark, 1 Jan 2027, 17:15: half lean approved)
}