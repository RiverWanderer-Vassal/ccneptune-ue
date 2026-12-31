package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Dice on the battlefield (core standard "Dice on the battlefield"; Mark, 29 Dec 2026: "adopt the CCN approach as standard,
 * just adjust icon images (in this case, for dice), to suit"). From CCN UE's {@code BoardCanvas.paintBoardDice} in core
 * v0.132.0; the game supplies its dice faces (core {@code Dice3D}), its hexes and its words, and these place and mark them:
 * <ul>
 * <li><b>Size</b>: true to scale against the hex (CCN 18 mm on a 54 mm hex), never under 30 px on screen; with rings shown
 *     the dice lie further apart so a ring never runs under the next die ({@link #size}).</li>
 * <li><b>Where they land</b>: beside the target, on the neighbouring hexes best first ({@link #score}): never a die near the
 *     middle of a hex in the fight and never two dice in one (so a unit's strength is never covered); every die in view
 *     through a zoom; failing that, the dice in two groups on two such hexes ({@link #place}). Always on the battlefield.</li>
 * <li><b>Rings</b> round the dice that counted lie on the table at the die's base, drawn before the dice ({@link #ring}).</li>
 * <li><b>Caption</b>: who rolls while they fly, the result once settled; wrapped, never cut; under the dice, else above or
 *     beside, wherever it covers none of the fight's hexes ({@link #caption}).</li>
 * <li><b>Clearing</b> (the game's part): they stay until the next roll; a click clears them, a drag moves them (the drag's
 *     offset goes into {@link #group}).</li>
 * </ul>
 */
public final class DiceLanding {
  private DiceLanding() { }

  /** The sizes of one throw, in board units. */
  public static final class Size {
    public final double dieU, gap, jit, rowH, capH; public final boolean rings;
    Size(double dieU, double gap, double jit, double rowH, double capH, boolean rings) { this.dieU = dieU; this.gap = gap; this.jit = jit; this.rowH = rowH; this.capH = capH; this.rings = rings; }
  }
  /** dieUnits: the die's edge true to scale (board units); scale: screen pixels per board unit; rings: rings shown. */
  public static Size size(double dieUnits, double scale, boolean rings) {
    double dieU = Math.max(dieUnits, 30 / Math.max(scale, 1e-3));
    return new Size(dieU, dieU * (rings ? 0.62 : 0.32), rings ? 0.12 : 0.6, dieU * (rings ? 1.6 : 1.15), captionFont(scale) * 1.25 + 8, rings);
  }
  /** The caption's font size at this scale. */
  public static int captionFont(double scale) { return (int) Math.max(11, Math.round(13 / Math.max(scale, 0.35) * 0.9)); }

  /** A neighbouring hex as a landing place (lower is better): not a hex in the fight, no unit, no leader, next to the
   *  target, away from the unit that rolled. */
  public static double score(boolean inFight, boolean unit, boolean leader, boolean nextToTarget, double fromRoller) {
    return (inFight ? 5000 : 0) + (unit ? 1000 : 0) + (leader ? 400 : 0) + (nextToTarget ? 0 : 150) - fromRoller;
  }

  /**
   * Where n dice land round c (rows of three, a little jumbled as thrown dice lie; the k0-th die of the roll first), kept on
   * the battlefield (board 0..w, 0..h) and inside the part of it seen (visible, board units); the last entry is the group's
   * centre. b: the roll's place in the stack shown; from: the first roll's index (the jumble's seed); dx, dy: a drag.
   * R: the hex's radius.
   */
  public static double[][] group(Point2D c, int n, int b, int from, int k0, Size s, double R, double w, double h, Rectangle2D visible, double dx, double dy) {
    double dieU = s.dieU, gap = s.gap, jit = s.jit, rowH = s.rowH, capH = s.capH;
    int per = Math.min(3, Math.max(1, n)), rows = (n + per - 1) / per;
    double rowW = per * dieU + (per - 1) * gap;
    Point2D land = new Point2D.Double(c.getX() + dx, c.getY() + dy + b * (dieU * 2.6));
    double halfW = Math.max(rowW / 2 + dieU * 0.9, R * 2 + 7), up = (rows - 1) * rowH / 2 + dieU * 0.9, down = (rows - 1) * rowH / 2 + dieU * 0.9 + 4 + capH;
    land = new Point2D.Double(Math.max(halfW, Math.min(w - halfW, land.getX())), Math.max(up, Math.min(h - down, land.getY())));
    if (visible != null) { double vx0 = visible.getX(), vy0 = visible.getY(), vx1 = visible.getMaxX(), vy1 = visible.getMaxY();
      if (vx1 - vx0 > 2 * halfW && vy1 - vy0 > up + down)
        land = new Point2D.Double(Math.max(vx0 + halfW, Math.min(vx1 - halfW, land.getX())), Math.max(vy0 + up, Math.min(vy1 - down, land.getY()))); }
    double x0 = land.getX() - rowW / 2 + dieU / 2, y0 = land.getY() - (rows - 1) * rowH / 2;
    double[][] out = new double[n + 1][];
    for (int i = 0; i < n; i++) {
      Random jr = new Random(from * 7919L + b * 131 + i + k0);
      out[i] = new double[] { x0 + (i % per) * (dieU + gap) + (jr.nextDouble() - 0.5) * gap * jit, y0 + (i / per) * rowH + (jr.nextDouble() - 0.5) * gap * jit };
    }
    out[n] = new double[] { land.getX(), land.getY() };
    return out;
  }
  /** No die near the middle of a hex in the fight (fight: their centres; a small overlap at its edge is fine), and no such
   *  hex with two. */
  public static boolean clear(double[][] pos, List<Point2D> fight, double R) {
    int[] in = new int[fight.size()];
    for (int i = 0; i < pos.length - 1; i++) for (int k = 0; k < fight.size(); k++) {
      double d = fight.get(k).distance(pos[i][0], pos[i][1]);
      if (d < R * 0.62) return false;
      if (d < R * 0.95 && ++in[k] > 1) return false;
    }
    return true;
  }
  /** Two groups that do not lie on each other. */
  public static boolean apart(double[][] a, int na, double[][] b, int nb, double dieU) {
    for (int i = 0; i < na; i++) for (int j = 0; j < nb; j++) if (Math.hypot(a[i][0] - b[j][0], a[i][1] - b[j][1]) < dieU * 1.2) return false;
    return true;
  }

  /** Where a roll's dice lie: their places (the last entry the first group's centre), that centre, and how many dice are
   *  in the first group (n when they lie in one). */
  public static final class Landing {
    public final double[][] pos; public final Point2D land; public final int split;
    Landing(double[][] pos, Point2D land, int split) { this.pos = pos; this.land = land; this.split = split; }
  }
  /** The landing: the candidates (centres, best first, never empty) in turn, the first where the dice are clear of the
   *  fight and all in view (inView: the game's test of the first n places on screen), then the first clear one; else two
   *  groups on two of them; else the first candidate. */
  public static Landing place(List<Point2D> cands, int n, int b, int from, Size s, double R, double w, double h, Rectangle2D visible,
                              double dx, double dy, List<Point2D> fight, Predicate<double[][]> inView) {
    return place(cands, n, b, from, s, R, w, h, visible, dx, dy, fight, inView, null);
  }
  /** As above, with the game's own places to keep clear too (allowed: false where the dice would cover one; CCA: the key
   *  area, balloons, the First Strike card, the Epic Initiative boxes; from CCA UE 0.1.327), tested with clear. */
  public static Landing place(List<Point2D> cands, int n, int b, int from, Size s, double R, double w, double h, Rectangle2D visible,
                              double dx, double dy, List<Point2D> fight, Predicate<double[][]> inView, Predicate<double[][]> allowed) {
    Predicate<double[][]> ok = allowed == null ? q -> true : allowed;
    for (int pass = 0; pass < 2; pass++)
      for (Point2D c : cands) { double[][] q = group(c, n, b, from, 0, s, R, w, h, visible, dx, dy); if (clear(q, fight, R) && ok.test(q) && (pass == 1 || inView.test(q))) return new Landing(q, new Point2D.Double(q[n][0], q[n][1]), n); }
    if (n > 1 && cands.size() > 1) {   // two groups, round the hexes in the fight
      int a = (n + 1) / 2;
      for (int i = 0; i < cands.size(); i++) {
        double[][] qa = group(cands.get(i), a, b, from, 0, s, R, w, h, visible, dx, dy);
        if (!clear(qa, fight, R) || !ok.test(qa)) continue;
        for (int j = 0; j < cands.size(); j++) {
          if (j == i) continue;
          double[][] qb = group(cands.get(j), n - a, b, from, a, s, R, w, h, visible, dx, dy);
          double[][] all = new double[n + 1][]; for (int k = 0; k < a; k++) all[k] = qa[k]; for (int k = 0; k < n - a; k++) all[a + k] = qb[k];
          all[n] = qa[a];
          if (clear(all, fight, R) && ok.test(all) && apart(qa, a, qb, n - a, s.dieU)) return new Landing(all, new Point2D.Double(qa[a][0], qa[a][1]), a);
        }
      }
    }
    double[][] q = group(cands.get(0), n, b, from, 0, s, R, w, h, visible, dx, dy);
    return new Landing(q, new Point2D.Double(q[n][0], q[n][1]), n);
  }

  /** The ring round a die at rest, on the table at its base (its footprint seen at the board's slant): centred a little
   *  below the die's middle, wider than deep. */
  public static Ellipse2D baseRing(double lx, double ly, double dieU) {
    double rx = dieU * 0.8, ry = dieU * 0.44, cy = ly + dieU * 0.3;
    return new Ellipse2D.Double(lx - rx, cy - ry, rx * 2, ry * 2);
  }
  public static final Color HIT_RED = new Color(225, 35, 25), FLAG_YELLOW = new Color(255, 212, 30);
  /** A die that counted, ringed (a hit red, a flag yellow); draw before the dice so it never covers one. */
  public static void ring(Graphics2D g, double lx, double ly, double dieU, boolean hit) {
    Ellipse2D ring = baseRing(lx, ly, dieU);
    g.setColor(new Color(0, 0, 0, 120)); g.setStroke(new BasicStroke((float) (dieU * 0.11))); g.draw(ring);
    g.setColor(hit ? HIT_RED : FLAG_YELLOW); g.setStroke(new BasicStroke((float) (dieU * 0.07))); g.draw(ring);
  }
  /** The box round a group's dice (x0, y0: the first die's centre). */
  public static Rectangle2D box(double x0, double y0, int per, int rows, Size s) {
    double rowW = per * s.dieU + (per - 1) * s.gap;
    return new Rectangle2D.Double(x0 - s.dieU * 0.9, y0 - s.dieU * 0.9, rowW + s.dieU * 0.8, (rows - 1) * s.rowH + s.dieU * 1.8);
  }
  /** The caption, drawn: wrapped to 4 hex radii, never cut; under the dice (box), else above, else beside, wherever it
   *  covers least of the fight's hexes (fight: their outlines) and stays on the battlefield (height h); a band of the
   *  side's colour at its left. Returns its bounds. */
  public static Rectangle2D caption(Graphics2D g, String cap, double landX, Rectangle2D box, List<Shape> fight, double h, Color side, double R, double scale) {
    Font f = new Font("SansSerif", Font.BOLD, captionFont(scale)); g.setFont(f);
    FontMetrics fm = g.getFontMetrics(); double maxW = R * 4;
    cap = cap.trim(); int lw = (int) maxW, tw = TextFit.widest(fm, cap, lw), nl = TextFit.count(fm, cap, lw);
    double cw = tw + 14, chh = fm.getHeight() * nl + 4, cx = landX - cw / 2, cy = box.getMaxY() + 4;
    double[][] at = { { cx, cy }, { cx, box.getMinY() - chh - 4 }, { box.getMaxX() - cw, cy }, { box.getMinX(), cy }, { box.getMaxX() - cw, box.getMinY() - chh - 4 }, { box.getMinX(), box.getMinY() - chh - 4 } };
    double best = Double.MAX_VALUE;
    for (double[] a : at) {
      Rectangle2D cr = new Rectangle2D.Double(a[0], a[1], cw, chh); double cover = 0;
      for (Shape o : fight) if (o != null && o.intersects(cr)) { Area ar = new Area(o); ar.intersect(new Area(cr)); Rectangle2D ib = ar.getBounds2D(); cover += ib.getWidth() * ib.getHeight(); }
      if (a[1] < 0 || a[1] + chh > h) cover += 1e6;
      if (cover < best - 1e-6) { best = cover; cx = a[0]; cy = a[1]; }
      if (cover == 0) break;
    }
    g.setColor(new Color(20, 22, 18, 200)); g.fill(new RoundRectangle2D.Double(cx, cy, cw, chh, 10, 10));
    g.setColor(side == null ? Color.DARK_GRAY : side); g.fill(new Rectangle2D.Double(cx + 3, cy + 3, 4, chh - 6));
    g.setColor(Color.WHITE); TextFit.draw(g, cap, cx + 10, cy + fm.getAscent() + 2, tw, -1);
    return new Rectangle2D.Double(cx, cy, cw, chh);
  }

  /**
   * Whether a press lands on the dice on the battlefield: on one of their parts (each roll's dice, each die, each caption,
   * as the game drew them), never on the board between them. Neptune found it (31 Dec 2026): one box round every roll
   * covered the units beside and between the rolls, so a press on such a unit moved or cleared the dice and the unit's
   * click or drag was lost. hitsOne says whether the press is on one part (the game's own test, e.g. through a tilt).
   */
  public static boolean pressed(java.util.List<? extends Rectangle2D> parts, java.util.function.Predicate<Rectangle2D> hitsOne) {
    if (parts == null) return false;
    for (Rectangle2D r : parts) if (r != null && hitsOne.test(r)) return true;
    return false;
  }
}
