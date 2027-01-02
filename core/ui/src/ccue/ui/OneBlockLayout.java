package ccue.ui;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where a hex's pieces stand in the One block view, for every C&amp;C UE module (Mark, 1 Jan 2027, 14:13: "the layout
 * model here is core and intended to be used by all CCue modules"; approved 17:15: flat, tilted, the base block's half
 * lean; standards "One block layout"). One block each for the unit and its Leader at the shared One block sizes
 * ({@link PieceSizes.Kind#oneW()}), the Leader showing a standard 13.5 mm beyond his unit's right side, 1 mm behind it;
 * the whole hex used, the area outside the hex as small as can be (a corner at most 3 mm over); a marker 1.5 mm clear of
 * the blocks, behind them where it can show whole; a round counter laid flat (Napoleonics' Paper Strength, Iconic +1)
 * in front of its unit where all of it shows; Ancients' base block (Baggage Wagon, Wagon Laager) under the unit or
 * Leader. On the tilted board the blocks stand at their feet, the counters and the base block lie on the board.
 *
 * <p>The search behind these places takes minutes, so core carries its answers for every mix ({@code OneBlockTable},
 * written by {@link #main}: {@code java ccue.ui.OneBlockLayout rows-N.tsv N/4} for N = 0..3, the rows joined and sorted,
 * then {@code --java rows.tsv OneBlockTable.java}; about 25 minutes); a mix not in the table takes the nearest one (Mark 15:53: "adapt the nearest match").
 *
 * <p>Places are millimetres from the hex's centre, x to the right, y towards the player. Flat view: a block's face
 * centre (its depth drawn up and to the right), a counter's centre, the base block's top's centre. Tilted view (ground
 * before the board's tilt): a block's x and the ground y of its front face's foot, a counter's centre on the ground,
 * the base block's x and the ground y of its near edge.
 */
public final class OneBlockLayout {
  private OneBlockLayout() {}

  /** The marker behind the unit: none, a square one (Napoleonics' square counter, Ancients' special unit marker), a round
   *  one (Battalion Mass). */
  public enum Marker { NONE, SQUARE, ROUND }

  /** One hex's pieces. */
  public static final class Mix {
    /** The unit's kind (FOOT, MOUNTED, WIDE, LARGE), or null for none. */
    public PieceSizes.Kind unit;
    public boolean leader;
    public Marker marker = Marker.NONE;
    /** A round counter laid flat in front of the unit (Paper Strength, Iconic +1). */
    public boolean flat;
    /** Ancients' base block. */
    public boolean base;
    /** The tilted board. */
    public boolean tilted;
    public Mix() {}
    public Mix(PieceSizes.Kind unit, boolean leader, Marker marker, boolean flat, boolean base, boolean tilted) {
      this.unit = unit; this.leader = leader; this.marker = marker; this.flat = flat; this.base = base; this.tilted = tilted;
    }
    String key() { return (unit == null ? "-" : unit.name()) + "|" + (leader ? 1 : 0) + "|" + marker.name().charAt(0) + "|" + (flat ? 1 : 0) + "|" + (base ? 1 : 0) + "|" + (tilted ? 1 : 0); }
    Mix copy() { return new Mix(unit, leader, marker, flat, base, tilted); }
    @Override public String toString() { return key(); }
  }

  /** Where each piece stands (see the class comment); null for a piece not in the mix (or dropped by the nearest match). */
  public static final class Places {
    public double[] unit, leader, marker, flat, base;
    /** The mix these places were worked out for (the nearest one when the asked mix is not in the table). */
    public String mix;
    /** Labels view only: the marker, the counter laid flat, tucked partly under the labels, so drawn before them (Mark,
     *  1 Jan 2027, 19:59: counters in the hex's bottom corner "shift left and up slightly, even to underlie the blocks"). */
    public boolean markerUnder, flatUnder;
  }

  /** The base block: a Leader block laid flat, its long side across (mm). */
  public static double baseW() { return PieceSizes.Kind.LEADER.oneH(); }
  public static double baseH() { return PieceSizes.Kind.LEADER.oneW(); }
  public static double baseT() { return PieceSizes.Kind.LEADER.oneD(); }
  /** Flat view: the base block's top, a parallelogram round its centre (its far edge carried right and its depth squashed
   *  as the blocks' drawn depth); its thickness hangs below the near edge and the right side. */
  public static Shape baseTop(double cx, double cy) {
    double w = baseW(), h = baseH(), kx = OneBlockSolver.ONE_KX, ky = OneBlockSolver.ONE_KY;
    return new AffineTransform(1, 0, -kx, ky, cx - w / 2 + h / 2 * kx, cy - h / 2 * ky).createTransformedShape(new Rectangle2D.Double(0, 0, w, h));
  }
  /** Tilted view: the base block leans back half as far as the blocks' side faces (Mark 17:15, half lean). */
  public static final double LEAN = OneBlockTilt.LEAN;
  /** Tilted view: how far right a block whose foot stands on the base block is carried along its lean (mm on screen
   *  before scaling; cosTilt the board's foreshortening). */
  public static double onBase(Places p, double foot, double cosTilt) {
    if (p == null || p.base == null || foot > p.base[1] + 0.01 || foot < p.base[1] - baseH()) return 0;
    return LEAN * (p.base[1] - foot) * cosTilt;
  }

  private static volatile Map<String, Places> table;

  /** The places for this mix, or for the nearest mix in the table: a round counter laid flat dropped first, then a round
   *  marker taken as a square one, then the marker, then the base block, then the Leader. */
  public static Places get(Mix m) { return nearest(table(), m); }

  static Places nearest(Map<String, Places> t, Mix m) {
    Places p = t.get(m.key());
    if (p != null) return p;
    Mix n = m.copy();
    if (n.flat) { n.flat = false; p = t.get(n.key()); if (p != null) return p; }
    if (n.marker == Marker.ROUND) { n.marker = Marker.SQUARE; p = t.get(n.key()); if (p != null) return p; }
    if (n.marker != Marker.NONE) { n.marker = Marker.NONE; p = t.get(n.key()); if (p != null) return p; }
    if (n.base) { n.base = false; p = t.get(n.key()); if (p != null) return p; }
    if (n.leader && n.unit != null) { n.leader = false; p = t.get(n.key()); if (p != null) return p; }
    return null;
  }

  static Map<String, Places> table() {
    Map<String, Places> t = table;
    if (t == null) synchronized (OneBlockLayout.class) {
      if ((t = table) == null) table = t = load(new java.io.ByteArrayInputStream(String.join("\n", OneBlockTable.ROWS).getBytes(StandardCharsets.UTF_8)));
    }
    return t;
  }

  static Map<String, Places> load(InputStream in) {
    Map<String, Places> t = new HashMap<>();
    if (in == null) return t;
    try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      for (String line; (line = r.readLine()) != null; ) {
        if (line.isEmpty() || line.startsWith("#")) continue;
        String[] f = line.split("\t");
        Places p = new Places(); p.mix = f[0];
        p.unit = pt(f[1]); p.leader = pt(f[2]); p.marker = pt(f[3]); p.flat = pt(f[4]); p.base = pt(f[5]);
        if (f.length > 6) { p.markerUnder = f[6].indexOf('m') >= 0; p.flatUnder = f[6].indexOf('f') >= 0; }
        t.put(f[0], p);
      }
    } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    return t;
  }
  static double[] pt(String s) {
    if (s.equals("-")) return null;
    String[] v = s.split(" "); return new double[] { Double.parseDouble(v[0]), Double.parseDouble(v[1]) };
  }
  static String fmt(double x, double y) { return Double.isNaN(x) ? "-" : String.format(Locale.ROOT, "%.2f %.2f", x, y); }

  // ---- the search (slow: run by main to write the table) ----

  /** Tilted view: no piece alone in its hex stands with its foot further forward than this (mm in front of the
   *  middle), the mounted block's place. The tall pieces (a Leader alone, a large block alone) stood about 3 mm nearer the
   *  front edge than the rest (Mark, 1 Jan 2027, 21:15, on the tilted sheet's Leader alone: "bottom edge slightly back"). */
  public static final double LONE_FOOT_MAX = 14.45;
  /** Works out the places for one mix (seconds to minutes); null when the search has no answer for it. */
  /** Tilted, a square marker at the upper left of a unit and its Leader: the unit and Leader move left towards it, and the
   *  marker left over the hex edge where there was no room, as far as keeps 1.5 mm clear between the drawn marker and
   *  the unit (mm; measured on the drawn board, Ancients 0.1.428 at 45 degrees; Mark, 2 Jan 2027, 10:58: "the leader and,
   *  to some extent, the unit block, can be shifted left, as long as not overlapping the marker piece"). */
  static final Map<String, double[]> MARKER_ROOM = new HashMap<>();
  static {
    MARKER_ROOM.put("FOOT|1|S|0|0|1", new double[] { -2.5, -2.5, -4 });     // the marker 1.5 mm over the hex edge (3 mm allowed)
    MARKER_ROOM.put("MOUNTED|1|S|0|0|1", new double[] { -3, -3, 0 });
  }
  static Places solve(Mix m) {
    Places p = solve1(m);
    double[] r = p == null ? null : MARKER_ROOM.get(m.key());
    if (r != null) {
      if (p.unit != null) p.unit = new double[] { p.unit[0] + r[0], p.unit[1] };
      if (p.leader != null) p.leader = new double[] { p.leader[0] + r[1], p.leader[1] };
      if (p.marker != null) p.marker = new double[] { p.marker[0] + r[2], p.marker[1] };
    }
    return p;
  }
  static Places solve1(Mix m) {
    Places p = solve0(m);
    if (p != null && m.tilted && !m.base && !m.flat && m.marker == Marker.NONE && (m.unit == null) == m.leader) {   // a piece alone
      if (p.unit != null && p.unit[1] > LONE_FOOT_MAX) p.unit = new double[] { p.unit[0], LONE_FOOT_MAX };
      if (p.leader != null && p.leader[1] > LONE_FOOT_MAX) p.leader = new double[] { p.leader[0], LONE_FOOT_MAX };
    }
    return p;
  }
  static Places solve0(Mix m) {
    PieceSizes.Kind L = PieceSizes.Kind.LEADER, u = m.unit;
    double mk = PieceSizes.Kind.MARKER.wMm;
    OneBlockBase.W = OneBlockSolver.h(L); OneBlockBase.H = OneBlockSolver.w(L); OneBlockBase.T = OneBlockSolver.d(L);
    Places p = new Places(); p.mix = m.key();
    boolean counters = m.flat || m.marker == Marker.ROUND;
    if (counters) {   // Napoleonics' counters: a unit and its Leader, no base block
      if (u == null || !m.leader || m.base || u == PieceSizes.Kind.LARGE) return null;
      int which = m.marker == Marker.ROUND ? 2 : m.marker == Marker.SQUARE ? 0 : 1;
      if (!m.flat && which != 2) return null;
      OneBlockTilt.Hex h = OneBlockTilt.ccn(m.key(), which, u);
      if (!m.flat) h.counters.removeIf(c -> (boolean) c[3] && c[5] != null && !"BM".equals(c[5]));
      if (m.tilted) h = OneBlockTilt.tilted(h);
      return h == null ? null : fromHex(p, h, m);
    }
    if (u == null && !m.leader) {   // a base block on its own (Ancients' Baggage Wagon or Wagon Laager): in the hex's middle
      if (!m.base || m.marker != Marker.NONE || m.flat) return null;
      p.base = m.tilted ? new double[] { 0, baseH() / 2 } : new double[] { 0, 0 };
      return p;
    }
    if (u == null && m.marker != Marker.NONE) return null;
    if (!m.tilted && u != null && m.leader && !m.base && u != PieceSizes.Kind.LARGE) {   // the approved Napoleonics sheet's search
      List<double[]> cs = OneBlockSolver.solve(u, L);
      if (m.marker == Marker.NONE) { double[] c = cs.get(0); p.unit = new double[] { c[0], c[1] }; p.leader = new double[] { c[2], c[3] }; return p; }
      double[] p0 = cs.get(0), pm = null, m1 = null;
      for (int pass = 0; pass < 2 && pm == null; pass++)
        for (int i = 0; i < Math.min(200, cs.size()) && pm == null; i += (i < 20 ? 1 : 4)) {
          if (pass == 0 && cs.get(i)[5] > p0[5] + 30) continue;
          double[] mm = OneBlockSolver.marker(cs.get(i), u, L, mk);
          if (pass == 0 ? mm[2] >= 1 : mm[2] >= 0.75 - 1e-9) { pm = cs.get(i); m1 = mm; }
        }
      if (pm == null) { pm = p0; m1 = OneBlockSolver.marker(p0, u, L, mk); }
      p.unit = new double[] { pm[0], pm[1] }; p.leader = new double[] { pm[2], pm[3] }; p.marker = new double[] { m1[0], m1[1] };
      return p;
    }
    boolean mar = m.marker != Marker.NONE, relaxed = u == PieceSizes.Kind.LARGE;
    double[] q = OneBlockBase.layout(u, m.leader ? L : null, m.base, mar, relaxed, mk);
    if (q == null && !relaxed) q = OneBlockBase.layout(u, m.leader ? L : null, m.base, mar, true, mk);
    if (q == null) return null;
    if (m.tilted) {
      OneBlockTilt.Hex h = OneBlockTilt.fromLayout(m.key(), u, m.leader, m.base, mar, relaxed);
      OneBlockTilt.Hex th = OneBlockTilt.tilted(h);
      return th == null ? null : fromHex(p, th, m);
    }
    if (u != null) p.unit = new double[] { q[0], q[1] };
    if (m.leader) p.leader = new double[] { q[2], q[3] };
    if (m.base) p.base = new double[] { q[4], q[5] };
    if (mar) p.marker = new double[] { q[6], q[7] };
    return p;
  }

  /** Places from a worked-out hex: tilted, ground places as they are; flat, block faces' centres. */
  static Places fromHex(Places p, OneBlockTilt.Hex h, Mix m) {
    for (Object[] b : h.blocks) {
      PieceSizes.Kind k = (PieceSizes.Kind) b[0]; double x = (double) b[1], foot = (double) b[2];
      double[] at = m.tilted ? new double[] { x, foot } : new double[] { x, foot - OneBlockSolver.h(k) / 2 };
      if (k == PieceSizes.Kind.LEADER && p.leader == null && m.leader) p.leader = at; else p.unit = at;
    }
    for (Object[] c : h.counters) {
      double[] at = { (double) c[0], (double) c[1] };
      boolean round = (boolean) c[3]; String text = (String) c[5];
      if (!round || "BM".equals(text)) p.marker = at; else p.flat = at;
    }
    if (h.base != null) p.base = new double[] { h.base[0], h.base[1] };
    return p;
  }

  /** Every mix the search answers, in a fixed order. */
  static List<Mix> allMixes() {
    List<Mix> l = new ArrayList<>();
    PieceSizes.Kind[] units = { null, PieceSizes.Kind.FOOT, PieceSizes.Kind.MOUNTED, PieceSizes.Kind.WIDE, PieceSizes.Kind.LARGE };
    for (boolean t : new boolean[] { false, true }) {
      for (PieceSizes.Kind u : units) for (boolean lead : new boolean[] { false, true }) for (boolean base : new boolean[] { false, true })
        for (Marker mk : new Marker[] { Marker.NONE, Marker.SQUARE }) {
          if (u == null && (mk != Marker.NONE || !lead && !base)) continue;
          l.add(new Mix(u, lead, mk, false, base, t));
        }
      for (PieceSizes.Kind u : new PieceSizes.Kind[] { PieceSizes.Kind.FOOT, PieceSizes.Kind.MOUNTED, PieceSizes.Kind.WIDE }) {
        l.add(new Mix(u, true, Marker.NONE, true, false, t));
        l.add(new Mix(u, true, Marker.SQUARE, true, false, t));
        l.add(new Mix(u, true, Marker.ROUND, true, false, t));
        l.add(new Mix(u, true, Marker.ROUND, false, false, t));
      }
    }
    return l;
  }

  /** Works out the table's rows: {@code java ccue.ui.OneBlockLayout rows.tsv [i/k]}. A mix the search has no place for
   *  is left out (the nearest mix stands in). */
  public static void main(String[] a) throws Exception {
    if (a.length == 3 && a[0].equals("--java")) { writeJava(a[1], a[2]); return; }
    List<Mix> mixes = allMixes();
    String[] rows = new String[mixes.size()];
    // the search keeps static state, so split the work between processes: "i/k" does every k-th mix from the i-th
    int part = 0, parts = 1; if (a.length > 1) { String[] pk = a[1].split("/"); part = Integer.parseInt(pk[0]); parts = Integer.parseInt(pk[1]); }
    for (int i = part; i < mixes.size(); i += parts) {
      Mix m = mixes.get(i); long t0 = System.currentTimeMillis();
      Places p = solve(m);
      rows[i] = p == null ? null : m.key() + "\t" + f(p.unit) + "\t" + f(p.leader) + "\t" + f(p.marker) + "\t" + f(p.flat) + "\t" + f(p.base);
      System.out.println(m.key() + (p == null ? " none" : " ok") + " " + (System.currentTimeMillis() - t0) + " ms"); System.out.flush();
    }
    StringBuilder sb = new StringBuilder();
    for (String r : rows) if (r != null) sb.append(r).append('\n');
    java.nio.file.Files.write(java.nio.file.Paths.get(a[0]), sb.toString().getBytes(StandardCharsets.UTF_8));
  }

  /** Writes OneBlockTable.java from the rows main wrote (joined from its parts and sorted):
   *  {@code java ccue.ui.OneBlockLayout --java rows.tsv ui/src/ccue/ui/OneBlockTable.java}. */
  static void writeJava(String tsv, String out) throws java.io.IOException {
    StringBuilder sb = new StringBuilder("package ccue.ui;\n\n/** The One block places for every mix, written by {@code OneBlockLayout} (its search takes minutes; see there). Do not edit. */\nfinal class OneBlockTable {\n  private OneBlockTable() {}\n  /** mix (unit|leader|marker N/S/R|flat counter|base block|tilted), then unit, leader, marker, flat counter, base block, mm from the hex's centre. */\n  static final String[] ROWS = {\n");
    for (String r : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(tsv))) if (!r.isEmpty()) sb.append("    \"").append(r.replace("\t", "\\t")).append("\",\n");
    sb.append("  };\n}\n");
    java.nio.file.Files.write(java.nio.file.Paths.get(out), sb.toString().getBytes(StandardCharsets.UTF_8));
  }
  static String f(double[] p) { return p == null ? "-" : fmt(p[0], p[1]); }
}
