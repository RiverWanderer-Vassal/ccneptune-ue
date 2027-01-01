package ccue.ui;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a hex's pieces lie in the Labels view, for every C&amp;C UE module (Mark, 1 Jan 2027, 21:48: "Yes to the labels
 * sheet", for all five games; standards "Labels layout"). The same model as the One block view ({@link OneBlockLayout})
 * at the Labels sizes ({@link PieceSizes.Kind#labelW()}), with no depth and never on a tilted board: the Leader shows
 * 8 mm beyond his unit's right side (13.5 mm cannot fit the large labels), set back 1 mm plus One block's 3.5 mm depth;
 * every counter whole, face-on and bevelled ({@code Bevel.of}), 1.5 mm clear of the labels; the counters in the hex's
 * bottom corner (Napoleonics' Paper Strength) shifted left and up, about a fifth of them under the labels, the labels
 * then coming down as far as the bottom allows so no Leader rises over the top edge (Mark 19:59); on Ancients' base
 * block a label hiding most of it stands a little left and the base block a little right (Mark 20:25).
 *
 * <p>Like One block, the search takes minutes, so core carries its answers ({@code LabelTable}, written by
 * {@link #main}: {@code java ccue.ui.LabelLayout rows-N.tsv N/4} for N = 0..3, the rows joined and sorted, then
 * {@code --java rows.tsv LabelTable.java}); a mix not in the table takes the nearest one.
 *
 * <p>Places are millimetres from the hex's centre, x to the right, y towards the player: a label's centre, a counter's
 * centre, the base block's centre (a Leader label laid flat: {@link #baseW()} across, {@link #baseH()} deep). Draw the
 * base block first, then the counters marked {@code markerUnder}/{@code flatUnder}, then the rest back to front by
 * their bottom edges (a label's bottom, a counter's bottom).
 */
public final class LabelLayout {
  private LabelLayout() {}

  /** The base block in the Labels view: a Leader label laid flat, its long side across (mm). */
  public static double baseW() { return PieceSizes.Kind.LEADER.labelH(); }
  public static double baseH() { return PieceSizes.Kind.LEADER.labelW(); }

  private static volatile Map<String, OneBlockLayout.Places> table;

  /** The places for this mix (its {@code tilted} is ignored: Labels are never tilted), or for the nearest mix in the
   *  table, in {@link OneBlockLayout#get}'s order. */
  public static OneBlockLayout.Places get(OneBlockLayout.Mix m) {
    OneBlockLayout.Mix f = m.copy(); f.tilted = false;
    return OneBlockLayout.nearest(table(), f);
  }

  static Map<String, OneBlockLayout.Places> table() {
    Map<String, OneBlockLayout.Places> t = table;
    if (t == null) synchronized (LabelLayout.class) {
      if ((t = table) == null) table = t = OneBlockLayout.load(new java.io.ByteArrayInputStream(String.join("\n", LabelTable.ROWS).getBytes(StandardCharsets.UTF_8)));
    }
    return t;
  }

  // ---- the search (slow: run by main to write the table) ----

  /** Works out the places for one mix; null when the search has no answer for it. */
  static OneBlockLayout.Places solve(OneBlockLayout.Mix m) {
    OneBlockSolver.labels(true);
    PieceSizes.Kind L = PieceSizes.Kind.LEADER, u = m.unit;
    OneBlockBase.W = baseW(); OneBlockBase.H = baseH(); OneBlockBase.T = 0;
    OneBlockLayout.Places p = new OneBlockLayout.Places(); p.mix = m.key();
    OneBlockLayout.Marker mk = m.marker;
    boolean counters = m.flat || mk == OneBlockLayout.Marker.ROUND;
    OneBlockTilt.Hex h;
    if (counters) {   // Napoleonics' counters: a unit and its Leader, no base block
      if (u == null || !m.leader || m.base || u == PieceSizes.Kind.LARGE) return null;
      int which = mk == OneBlockLayout.Marker.ROUND ? 2 : mk == OneBlockLayout.Marker.SQUARE ? 0 : 1;
      if (!m.flat && which != 2) return null;
      h = OneBlockTilt.ccn(m.key(), which, u);
      if (!m.flat) h.counters.removeIf(c -> (boolean) c[3] && c[5] != null && !"BM".equals(c[5]));
    } else {
      if (u == null && !m.leader) {   // a base block on its own: in the hex's middle
        if (!m.base || mk != OneBlockLayout.Marker.NONE) return null;
        p.base = new double[] { 0, 0 };
        return p;
      }
      if (u == null && mk != OneBlockLayout.Marker.NONE) return null;
      boolean mar = mk != OneBlockLayout.Marker.NONE, relaxed = u == PieceSizes.Kind.LARGE;
      double[] q = OneBlockBase.layout(u, m.leader ? L : null, m.base, mar, relaxed, OneBlockTilt.mk);
      if (q == null && !relaxed) { relaxed = true; q = OneBlockBase.layout(u, m.leader ? L : null, m.base, mar, true, OneBlockTilt.mk); }
      if (q == null) return null;
      h = OneBlockTilt.fromLayout(m.key(), u, m.leader, m.base, mar, relaxed);
    }
    OneBlockTilt.Hex t = OneBlockTilt.tilted(h);   // on a flat board: each counter where all of it shows, clear of the labels
    if (t == null) t = h;
    Set<Object[]> under = Collections.newSetFromMap(new IdentityHashMap<>());
    relax(t, under);
    for (Object[] b : t.blocks) {
      PieceSizes.Kind k = (PieceSizes.Kind) b[0]; double[] at = { (double) b[1], (double) b[2] - k.labelH() / 2 };
      if (k == L && p.leader == null && m.leader) p.leader = at; else p.unit = at;
    }
    for (Object[] c : t.counters) {
      double[] at = { (double) c[0], (double) c[1] };
      boolean round = (boolean) c[3]; String text = (String) c[5];
      if (!round || "BM".equals(text)) { p.marker = at; p.markerUnder = under.contains(c); } else { p.flat = at; p.flatUnder = under.contains(c); }
    }
    if (t.base != null) p.base = new double[] { t.base[0], t.base[1] - baseH() / 2 };
    return p;
  }

  static final double RC = OneBlockSolver.RC;
  /** how far (mm) the point lies outside the pointy-top hex (0 inside) */
  static double outP(double x, double y) { double half = RC * Math.cos(Math.PI / 6); return Math.max(0, Math.max(Math.abs(x) - half, (Math.abs(x) / Math.sqrt(3) + Math.abs(y) - RC) * Math.cos(Math.PI / 6))); }
  static double rectOut(double x0, double y0, double w, double h) { return Math.max(Math.max(outP(x0, y0), outP(x0 + w, y0)), Math.max(outP(x0, y0 + h), outP(x0 + w, y0 + h))); }
  /** the share of a counter under the labels */
  static double hidden(OneBlockTilt.Hex h, double x, double y, double d, boolean rd) {
    int n = 14, all = 0, hid = 0;
    for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
      double px = x - d / 2 + (i + .5) * d / n, py = y - d / 2 + (j + .5) * d / n;
      if (rd && Math.hypot(px - x, py - y) > d / 2) continue;
      all++;
      for (Object[] b : h.blocks) {
        PieceSizes.Kind k = (PieceSizes.Kind) b[0]; double bx = (double) b[1], f = (double) b[2];
        if (Math.abs(px - bx) < k.labelW() / 2 && py > f - k.labelH() && py < f) { hid++; break; }
      }
    }
    return hid / (double) Math.max(1, all);
  }

  /** Mark 19:59: the counters in the hex's bottom corner shift left and up, even to underlie the labels; the labels then
   *  move down as far as the bottom allows, so no Leader rises over the top edge. Mark 20:25: a label hiding most of its
   *  base block stands a little left, the base block a little right. */
  static void relax(OneBlockTilt.Hex h, Set<Object[]> under) {
    if (h.base != null) {
      double W = baseW(), H = baseH();
      for (Object[] b : h.blocks) {
        PieceSizes.Kind k = (PieceSizes.Kind) b[0]; double x = (double) b[1], f = (double) b[2];
        double ov = Math.max(0, Math.min(x + k.labelW() / 2, h.base[0] + W / 2) - Math.max(x - k.labelW() / 2, h.base[0] - W / 2));
        if (ov < W * 0.85 || h.blocks.size() > 1) continue;
        for (double sh = 3; sh >= 0; sh -= 0.25) {
          if (rectOut(x - sh - k.labelW() / 2, f - k.labelH(), k.labelW(), k.labelH()) > rectOut(x - k.labelW() / 2, f - k.labelH(), k.labelW(), k.labelH()) + 0.01) continue;
          if (rectOut(h.base[0] + sh - W / 2, h.base[1] - H, W, H) > rectOut(h.base[0] - W / 2, h.base[1] - H, W, H) + 0.01) continue;
          b[1] = x - sh; h.base[0] += sh; break;
        }
      }
      return;
    }
    double need = 0, room = 1e9;   // the labels down: as far as their tops need, never their feet out of the hex
    for (Object[] b : h.blocks) {
      PieceSizes.Kind k = (PieceSizes.Kind) b[0]; double x = (double) b[1], f = (double) b[2], w = k.labelW() / 2;
      need = Math.max(need, rectOut(x - w, f - k.labelH(), 2 * w, 0.001));
      for (double dy = 0; dy <= 12; dy += 0.25) if (rectOut(x - w, f + dy - 0.001, 2 * w, 0.001) > 0.01) { room = Math.min(room, dy - 0.25); break; }
    }
    List<Object[]> bottom = new ArrayList<>();
    for (Object[] c : h.counters) if ((double) c[1] + (double) c[2] / 2 > RC * 0.55) bottom.add(c);   // the counters in the hex's bottom corner
    double[] f0 = new double[h.blocks.size()]; for (int k = 0; k < f0.length; k++) f0[k] = (double) h.blocks.get(k)[2];
    double bestDown = 0, bestCost = 1e18; double[][] bestSpots = null;
    for (double down = 0; down <= Math.min(need, room) + 1e-9; down += 0.5) {   // the labels down, and the counters left and up under them
      for (int k = 0; k < f0.length; k++) h.blocks.get(k)[2] = f0[k] + down;
      double total = -1.2 * down; double[][] spots = new double[bottom.size()][]; boolean all = true;
      for (int q = 0; q < bottom.size(); q++) {
        Object[] c = bottom.get(q);
        double x0 = (double) c[0], y0 = (double) c[1], d = (double) c[2]; boolean rd = (boolean) c[3]; double bc = 1e18;
        for (double dx = 0; dx >= -12; dx -= 0.5) for (double dy = 4; dy >= -10; dy -= 0.5) {
          double x = x0 + dx, y = y0 + dy;
          if (rectOut(x - d / 2 - 1, y - d / 2 - 1, d + 2, d + 2) > 0.01) continue;   // whole inside the hex, 1 mm clear
          double hd = hidden(h, x, y, d, rd); if (hd > 0.35) continue;
          boolean clash = false;
          for (Object[] e : h.counters) if (e != c) { double ed = (double) e[2]; if (Math.abs(x - (double) e[0]) < (d + ed) / 2 + 1 && Math.abs(y - (double) e[1]) < (d + ed) / 2 + 1) clash = true; }
          if (clash) continue;
          double cost = Math.abs(hd - 0.2) * 6 + 0.8 * Math.abs(dx + 6) + 0.15 * Math.abs(dy + 2);   // left first, then up (Mark 19:59)
          if (cost < bc) { bc = cost; spots[q] = new double[] { x, y }; }
        }
        if (spots[q] == null) { all = false; break; }
        total += bc;
      }
      if (all && total < bestCost) { bestCost = total; bestDown = down; bestSpots = spots; }
    }
    for (int k = 0; k < f0.length; k++) h.blocks.get(k)[2] = f0[k] + (bestSpots == null ? 0 : bestDown);
    if (bestSpots != null) for (int q = 0; q < bottom.size(); q++) { bottom.get(q)[0] = bestSpots[q][0]; bottom.get(q)[1] = bestSpots[q][1]; under.add(bottom.get(q)); }
  }

  /** Every mix the search answers: One block's flat mixes. */
  static List<OneBlockLayout.Mix> allMixes() {
    List<OneBlockLayout.Mix> l = new ArrayList<>();
    for (OneBlockLayout.Mix m : OneBlockLayout.allMixes()) if (!m.tilted) l.add(m);
    return l;
  }

  /** Works out the table's rows: {@code java ccue.ui.LabelLayout rows.tsv [i/k]}, or writes LabelTable.java:
   *  {@code java ccue.ui.LabelLayout --java rows.tsv ui/src/ccue/ui/LabelTable.java}. */
  public static void main(String[] a) throws Exception {
    if (a.length == 3 && a[0].equals("--java")) { writeJava(a[1], a[2]); return; }
    List<OneBlockLayout.Mix> mixes = allMixes();
    String[] rows = new String[mixes.size()];
    int part = 0, parts = 1; if (a.length > 1) { String[] pk = a[1].split("/"); part = Integer.parseInt(pk[0]); parts = Integer.parseInt(pk[1]); }
    for (int i = part; i < mixes.size(); i += parts) {
      OneBlockLayout.Mix m = mixes.get(i); long t0 = System.currentTimeMillis();
      OneBlockLayout.Places p = solve(m);
      String un = (p != null && p.markerUnder ? "m" : "") + (p != null && p.flatUnder ? "f" : "");
      rows[i] = p == null ? null : m.key() + "\t" + OneBlockLayout.f(p.unit) + "\t" + OneBlockLayout.f(p.leader) + "\t" + OneBlockLayout.f(p.marker) + "\t" + OneBlockLayout.f(p.flat) + "\t" + OneBlockLayout.f(p.base) + "\t" + (un.isEmpty() ? "-" : un);
      System.out.println(m.key() + (p == null ? " none" : " ok") + " " + (System.currentTimeMillis() - t0) + " ms"); System.out.flush();
    }
    StringBuilder sb = new StringBuilder();
    for (String r : rows) if (r != null) sb.append(r).append('\n');
    java.nio.file.Files.write(java.nio.file.Paths.get(a[0]), sb.toString().getBytes(StandardCharsets.UTF_8));
  }

  static void writeJava(String tsv, String out) throws java.io.IOException {
    StringBuilder sb = new StringBuilder("package ccue.ui;\n\n/** The Labels view's places for every mix, written by {@code LabelLayout} (its search takes minutes; see there). Do not edit. */\nfinal class LabelTable {\n  private LabelTable() {}\n  /** mix (unit|leader|marker N/S/R|flat counter|base block|tilted), then unit, leader, marker, flat counter, base block (x y mm, or -), then the counters under the labels (m marker, f flat counter, or -) */\n  static final String[] ROWS = {\n");
    for (String r : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(tsv))) if (!r.isEmpty()) sb.append("    \"").append(r.replace("\t", "\\t")).append("\",\n");
    sb.append("  };\n}\n");
    java.nio.file.Files.write(java.nio.file.Paths.get(out), sb.toString().getBytes(StandardCharsets.UTF_8));
  }
}
