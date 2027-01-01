package ccue.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/**
 * One size per piece type for the <b>Labels</b> and <b>One block</b> views, the same in every game (core standard
 * "Labels and one block at shared sizes"). Mark, 30 Dec 2026: one scale per piece type for every game, a smaller foot
 * Leader in Samurai Battles; then (15:56-16:53) "put the leader behind the unit. and scale to match GMT relative
 * dimensions"; "borders are not needed around labels when they are on a block. labels on blocks should be at relative
 * size to the blocks"; "give the icons greater separation, but stay within the hex"; then (16:54) "left is best for multi-block. centre for figures (in the apex). right for the single block / label": here the Leader stands on the right.
 * <p>Sizes are GMT's block sizes in millimetres against the printed 54 mm hex. In the Labels view the label is that
 * size; in the One block view the block is, and its label fills it less {@link #BLOCK_MARGIN_MM} all round, with no outline. A Leader stands on
 * a tall block. {@link #places} puts a unit, its Leader (behind it, at the upper right, about 92% of him showing) and a
 * marker (behind, at the upper left, {@link #MARKER_GAP_MM} clear of both) in one hex, at least {@link #EDGE_MM} inside
 * it. Strength: Medieval's numeral, at the same distance from the picture's lower right corner in every game
 * ({@link #numeralOn}).
 */
public final class PieceSizes {
  private PieceSizes() {}

  /** A piece type and its block size (mm, width x height): GMT's printed blocks (foot 16, cavalry 21, large 26,
   *  artillery 26 x 21, Leader 21 x 26, Samurai Battles foot Leader 16 x 21), and a marker of 13 mm. */
  public enum Kind {
    FOOT(16, 16), MOUNTED(21, 21), LARGE(26, 26), WIDE(26, 21), LEADER(21, 26), FOOT_LEADER(16, 21), MARKER(13, 13);
    public final double wMm, hMm;
    Kind(double w, double h) { wMm = w; hMm = h; }
    /** The block's width in the One block view (mm): the same as the label in the Labels view. */
    public double blockMm() { return wMm; }
    /** The label's width on its block in the One block view (mm). */
    public double stickerMm() { return wMm * STICKER; }
    public boolean leader() { return this == LEADER || this == FOOT_LEADER; }
    /** The label's width in the <b>Labels</b> view (mm): foot {@link #LABEL_FOOT_MM}, mounted {@link #LABEL_MOUNTED_MM},
     *  the rest in proportion to their blocks (a foot Leader with the foot, everything else with the mounted). */
    public double labelW() { return wMm * labelScale(); }
    /** The label's height in the Labels view (mm). */
    public double labelH() { return hMm * labelScale(); }
    double labelScale() { return this == FOOT || this == FOOT_LEADER ? LABEL_FOOT_MM / FOOT.wMm : LABEL_MOUNTED_MM / MOUNTED.wMm; }
    /** The block's face in the <b>One block</b> view (mm): the Labels view's absolute sizes, foot 24, mounted 29.3, the rest
     *  in proportion (Mark, 1 Jan 2027, 11:09, on Ancients' smaller blocks: "the blocks should be bigger in this single
     *  block and label view. Adopt the absolute scaling from CCN for single block and label views (which should be
     *  core!!!)"). The block keeps its drawn thickness ({@link #DEPTH_MM}; Mark, 11:34: "When I say blocks I mean drawn 3d
     *  isomorphic"), and every piece is {@link #ONE_FIT} of its label (v0.238.0). The Blocks view keeps GMT's printed sizes ({@link #wMm}). */
    public double oneW() { return labelW() * ONE_FIT; }
    /** The block's face height in the One block view (mm). */
    public double oneH() { return labelH() * ONE_FIT; }
    /** The block's drawn thickness in the One block view (mm): in proportion to its face, {@link #ONE_DEPTH} of its
     *  shorter side, so the strength icons on its side face keep their shape (Mark, 1 Jan 2027, 12:16: "confirm that
     *  block thickness is in proportion (it needs to be to incorporate the strength-icons display option)"). */
    public double oneD() { return Math.min(oneW(), oneH()) * ONE_DEPTH; }
  }
  /** The Labels view's sizes (Mark, 31 Dec 2026, 22:29, from the proofs at 22:09-22:24: "Cav is standard for cav (medium
   *  blocks), inf for foot (small blocks). others are in proportion to the relative block sizes"): a foot label is
   *  24 mm, a mounted one 29.3 mm, against the printed 54 mm hex, everything inside the hex with the Leader tucked in
   *  behind as far as that takes (22:48, on the card: "29.3 mm, Leader tucked in"; beside cavalry about 40% of him
   *  shows, beside artillery about a quarter, behind a large label almost none). Labels alone; true scale stays in the
   *  Blocks view. */
  public static final double LABEL_FOOT_MM = 24.0, LABEL_MOUNTED_MM = 29.3;
  /** In the Labels view a Leader stands closer in behind his unit: at most this share of him shows (Mark, 31 Dec 2026,
   *  21:54: "the leader and unit blocks can nudge in together a bit not so that the hex edge is not overlapped"). */
  public static final double LABEL_LEADER_SHOWS = 0.75;
  /** A label on its block in the One block view is 86% of the block's face, as GMT's stickers on their blocks. */
  /** Before v0.198.0 a label on a block was this share of it; now {@link #BLOCK_MARGIN_MM} all round. */
  @Deprecated
  public static final double STICKER = 0.86;
  /** Kept for games still reading it: the block face over its label. */
  public static final double BLOCK_FACE = 1 / STICKER;
  /** Napoleonics' army-colour edge round a label in the Labels view (mm), the same on every label (Mark 16:37). */
  public static final double BORDER_MM = 0.8;
  /** The least room between any piece and the hex's edge (mm). */
  public static final double EDGE_MM = 1.0;
  /** A marker stands this far from the unit and from its Leader, the same from both in every case, measured from what
   *  shows of each, block sides included (mm; Mark 16:37 "space the marker away from the pieces", 17:37 "use the same
   *  relative spacing away from the other 2 in all cases"). */
  public static final double MARKER_GAP_MM = 2.5;
  /** How much of a Leader shows behind his unit at most (share of his face). */
  public static final double LEADER_SHOWS = 0.92;
  static final double HEX_MM = 54, DEPTH_MM = 1.75;

  /** The scale that draws a face of facePx pixels at this type's size (board units per pixel): the label in the Labels
   *  view, the block in the One block view. */
  public static double scale(Kind k, boolean block, double facePx, double unitsPerMm, double fallback) {
    return TrueSize.scale(k.wMm, facePx, unitsPerMm, fallback);
  }

  /** Where the pieces of one hex stand, in mm from the hex centre (x right, y down): unit, Leader, marker centres. */
  public static final class Places {
    public final Point2D unit, leader, marker;
    Places(Point2D u, Point2D l, Point2D m) { unit = u; leader = l; marker = m; }
    static Point2D at(Point2D p, double unitsPerMm) { return new Point2D.Double(p.getX() * unitsPerMm, p.getY() * unitsPerMm); }
    public Point2D unit(double unitsPerMm) { return at(unit, unitsPerMm); }
    public Point2D leader(double unitsPerMm) { return at(leader, unitsPerMm); }
    public Point2D marker(double unitsPerMm) { return at(marker, unitsPerMm); }
  }
  private static final java.util.Map<String, Places> PLACES = new java.util.concurrent.ConcurrentHashMap<>();

  /** The places for a unit of kind unit with a Leader of kind leader (null: none) and a marker; block = the One block
   *  view (its blocks' depth counts). A unit alone stands in the middle; a Leader alone too. Worked out once per
   *  combination: the Leader behind the unit at its upper right, touching it, as much of him showing as
   *  {@link #LEADER_SHOWS} allows; the marker clear of both at the upper left; all of it inside the hex. */
  public static Places places(Kind unit, Kind leader, boolean block) {
    if (unit == null) return new Places(new Point2D.Double(), new Point2D.Double(), solve(Kind.MOUNTED, Kind.LEADER, block).marker);
    return PLACES.computeIfAbsent(unit + "/" + (leader == null ? Kind.LEADER : leader) + "/" + block,
        k -> solve(unit, leader == null ? Kind.LEADER : leader, block));
  }
  /** The places in the <b>Labels</b> view: the labels at their Labels sizes ({@link Kind#labelW}), the Leader closer in
   *  ({@link #LABEL_LEADER_SHOWS}), all of it at least {@link #EDGE_MM} inside the hex. */
  public static Places labelPlaces(Kind unit, Kind leader) {
    Kind l = leader == null ? Kind.LEADER : leader;
    if (unit == null) return new Places(new Point2D.Double(), new Point2D.Double(), labelPlaces(Kind.MOUNTED, Kind.LEADER).marker);
    return PLACES.computeIfAbsent(unit + "/" + l + "/labels", k -> solve(unit.labelW(), unit.labelH(), l.labelW(), l.labelH(),
        Kind.MARKER.wMm, false, LABEL_LEADER_SHOWS, unit + " and " + l + " (Labels)"));
  }
  /** Whether a Pieces view offers the tilted board (Mark, 1 Jan 2027, 11:34: "3d, I have been using to refer to the tilted
   *  board - which only applies to multiblock and figures"; 12:06: "in ancients a single block display can also use tilted.
   *  That is probably correct, we should allow that, just not for labels though"): Blocks, Figures and One block, whose
   *  blocks stand on the tilted board with their bottom edges on it; Labels, flat counters, always on the flat board.
   *  {@code view} is the game's Pieces choice id ("BLOCKS", "FIGURES", "ONE_NUMBER", "ONE_ICONS", "LABELS"...). */
  public static boolean tiltFor(String view) { return view != null && !view.startsWith("LABELS"); }
  /** In the One block view, a cavalry, artillery or large unit with a Leader and that Leader are drawn at this much of
   *  their size, so about 60-75% of the Leader shows beside it (at full size a large block hides nearly all of him);
   *  a foot unit and any unit on its own keep full size (core v0.237.0). */
  public static final double ONE_PAIR_FIT = 1;
  /** Kept for games built on v0.237.0: 1 since v0.238.0, as every One block piece is at {@link #ONE_FIT}. */
  public static double onePairScale(Kind unit) { return 1; }
  /** Every piece in the One block view is this much of its Labels size (Mark, 1 Jan 2027, 12:16, from the picture of
   *  every block at 85%: "ok - go with 85%"): infantry 20.4 mm, cavalry 24.9 mm, with clear ground between hexes and
   *  the Leader showing beside any unit (core v0.238.0). */
  public static final double ONE_FIT = 0.85;
  /** A One block piece's thickness against its face's shorter side: the Napoleonics v5 block's (11 of 79). */
  public static final double ONE_DEPTH = 11 / 79.0;
  /** The places in the <b>One block</b> view: the blocks at {@link Kind#oneW} with their drawn thickness counted, the Leader
   *  tucked in behind his unit as in Labels (at most 75% of him showing), his bottom edge never lower than the unit's, a
   *  big unit and its Leader at {@link #onePairScale} (draw them so), all inside the hex (core v0.232.0, v0.233.0; Mark, 1 Jan 2027, 11:09 and 11:34). */
  public static Places onePlaces(Kind unit, Kind leader) {
    Kind l = leader == null ? Kind.LEADER : leader;
    if (unit == null) return new Places(new Point2D.Double(), new Point2D.Double(), onePlaces(Kind.MOUNTED, Kind.LEADER).marker);
    return PLACES.computeIfAbsent(unit + "/" + l + "/one", k -> solve(unit.oneW(), unit.oneH(), l.oneW(), l.oneH(),
        Kind.MARKER.wMm, unit.oneD(), l.oneD(), LABEL_LEADER_SHOWS, unit + " and " + l + " (One block)", true));
  }
  /** Works out every combination's places on a background thread (about 3 s in all), so the board never waits. */
  public static void warm() {
    Thread t = new Thread(() -> {
      for (boolean b : new boolean[] { false, true }) for (Kind u : new Kind[] { Kind.FOOT, Kind.MOUNTED, Kind.LARGE, Kind.WIDE })
        for (Kind l : new Kind[] { Kind.LEADER, Kind.FOOT_LEADER }) { places(u, l, b); if (!b) labelPlaces(u, l); else onePlaces(u, l); }
    }, "PieceSizes places");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
  }
  static { warm(); }
  /** The places for a unit with nothing else in its hex: the middle. */
  public static Point2D alone() { return new Point2D.Double(); }

  static double margin(double x, double y) {   // distance inside the pointy-top 54 mm hex (negative: outside), mm
    double ap = HEX_MM / 2, rc = HEX_MM / Math.sqrt(3), ax = Math.abs(x), ay = Math.abs(y);
    return Math.min(ap - ax, (rc - ay - ax * Math.tan(Math.PI / 6)) * Math.cos(Math.PI / 6));
  }
  static double boxMargin(double cx, double cy, double w, double h, boolean block) { return boxMargin(cx, cy, w, h, block ? DEPTH_MM : 0); }
  static double boxMargin(double cx, double cy, double w, double h, double dep) {
    boolean block = dep > 0; final double DEPTH_MM = dep;
    double m = Math.min(Math.min(margin(cx - w / 2, cy - h / 2), margin(cx + w / 2, cy - h / 2)), Math.min(margin(cx - w / 2, cy + h / 2), margin(cx + w / 2, cy + h / 2)));
    // the block's depth shows up and to the right; solve() works turned round (Leader on the left), so here it goes left
    if (block) m = Math.min(m, Math.min(Math.min(margin(cx + w / 2 - DEPTH_MM, cy - h / 2 - DEPTH_MM), margin(cx - w / 2 - DEPTH_MM, cy - h / 2 - DEPTH_MM)), margin(cx - w / 2 - DEPTH_MM, cy + h / 2 - DEPTH_MM)));
    return m;
  }
  static double overlap(double ax, double ay, double aw, double ah, double bx, double by, double bw, double bh) {
    double w = Math.min(ax + aw / 2, bx + bw / 2) - Math.max(ax - aw / 2, bx - bw / 2), h = Math.min(ay + ah / 2, by + bh / 2) - Math.max(ay - ah / 2, by - bh / 2);
    return w > 0 && h > 0 ? w * h : 0;
  }
  /** The gap between two pieces as they show (mm): their boxes, each with its block's sides (depth d) up and to the
   *  left, as solve() works turned round. 0 when they touch or overlap. */
  static double gap(double ax, double ay, double aw, double ah, double bx, double by, double bw, double bh, double d) {
    double gx = Math.max(Math.max(ax - aw / 2 - d - (bx + bw / 2), bx - bw / 2 - d - (ax + aw / 2)), 0);
    double gy = Math.max(Math.max(ay - ah / 2 - d - (by + bh / 2), by - bh / 2 - d - (ay + ah / 2)), 0);
    return Math.hypot(gx, gy);
  }
  static Places solve(Kind unit, Kind leader, boolean block) {
    return solve(unit.wMm, unit.hMm, leader.wMm, leader.hMm, Kind.MARKER.wMm, block, LEADER_SHOWS, unit + " and " + leader);
  }
  static Places solve(double uw, double uh, double lw, double lh, double mk, boolean block, double maxShows, String what) { return solve(uw, uh, lw, lh, mk, block, maxShows, what, false); }
  /** feetLevel: the Leader's bottom edge never lower than his unit's, so the unit in front never looks hung on him (One
   *  block; Mark, 1 Jan 2027, 11:09, "block bottom edges should always appear grounded to the board"). */
  static Places solve(double uw, double uh, double lw, double lh, double mk, boolean block, double maxShows, String what, boolean feetLevel) {
    return solve(uw, uh, lw, lh, mk, block ? DEPTH_MM : 0, block ? DEPTH_MM : 0, maxShows, what, feetLevel);
  }
  /** As above, the unit's block {@code du} mm thick and the Leader's {@code dl} (0: flat labels). */
  static Places solve(double uw, double uh, double lw, double lh, double mk, double du, double dl, double maxShows, String what, boolean feetLevel) {
    double dep = Math.max(du, dl);
    double rc = HEX_MM / Math.sqrt(3);
    java.util.List<double[]> cands = new java.util.ArrayList<>();   // {shows, margin, ux, uy, lx, ly}
    boolean wide = maxShows < LEADER_SHOWS;   // the Labels view's bigger pieces need a wider search
    for (double ux = wide ? -12 : -6; ux <= 12; ux += 1) for (double uy = wide ? -8 : -2; uy <= 16; uy += 1) {
      double mu = boxMargin(ux, uy, uw, uh, du);
      if (mu < EDGE_MM) continue;
      double st = maxShows < LEADER_SHOWS ? 1.0 : 0.5;
      for (double lx = ux - uw / 2 - lw / 2; lx <= ux; lx += st) for (double ly = uy - uh / 2 - lh / 2 - 4; ly <= (maxShows < LEADER_SHOWS ? uy : uy - uh / 2); ly += st) {
        double ov = overlap(lx, ly, lw, lh, ux, uy, uw, uh);
        if (ov == 0) continue;                       // he stands behind his unit, touching it
        if (feetLevel && ly + lh / 2 > uy + uh / 2 + 1e-9) continue;   // his foot no lower than the unit's
        double shows = 1 - ov / (lw * lh);
        if (shows > maxShows + 1e-9) continue;
        double ml = boxMargin(lx, ly, lw, lh, dl);
        if (ml < EDGE_MM) continue;
        cands.add(new double[] { Math.round(shows * 100) / 100.0, Math.min(mu, ml), ux, uy, lx, ly });
      }
    }
    cands.sort((p, q) -> p[0] != q[0] ? Double.compare(q[0], p[0]) : Double.compare(q[1], p[1]));
    // the marker: the same gap (MARKER_GAP_MM) from the unit and from the Leader, measured between what shows of each
    // (a block's sides included), as high and as far out as the hex allows (Mark 17:37: "up a bit, off to the left a
    // bit more. use the same relative spacing away from the other 2 in all cases")
    double[] best = null; double bestM = -1, bestS = -1, bestH = -1e9;
    double d = dep, G = MARKER_GAP_MM, ms = maxShows < LEADER_SHOWS ? 0.5 : 0.25, tol = ms / 2 + 0.005;   // the Labels view searches coarser (its pieces are bigger), so the board never waits
    for (int i = 0; i < cands.size() && (i < 400 || best == null); i++) {   // past the best 400 only if none fits yet
      double[] c = cands.get(i); double ux = c[2], uy = c[3], lx = c[4], ly = c[5];
      for (double mx = ux - uw / 2; mx <= ux + uw / 2 + mk + G; mx += ms) for (double my = -rc; my <= uy; my += ms) {
        double gu = gap(mx, my, mk, mk, ux, uy, uw, uh, d), gl = gap(mx, my, mk, mk, lx, ly, lw, lh, d);
        if (Math.abs(gu - G) > tol || Math.abs(gl - G) > tol) continue;
        double mm = boxMargin(mx, my, mk, mk, dep);
        if (mm < EDGE_MM) continue;
        double m = Math.round(c[1] * 10) / 10.0, high = mx - my;   // the unit's and Leader's room first, then the marker out (right, turned round) and up
        if (c[0] > bestS || (c[0] == bestS && (m > bestM || (m == bestM && high > bestH)))) { bestS = c[0]; bestM = m; bestH = high; best = new double[] { ux, uy, lx, ly, mx, my }; }
      }
    }
    if (best == null) {   // no room for the gap (Ancients' large blocks with a Leader in One block): as far from both as it can
      double far = -1;
      for (int i = 0; i < cands.size(); i++) {
        double[] c = cands.get(i); double ux = c[2], uy = c[3], lx = c[4], ly = c[5];
        if (lx > ux - uw / 4) continue;              // he still stands to the side (right, once turned round)
        for (double mx = ux - uw / 2; mx <= ux + uw / 2 + mk + G; mx += ms) for (double my = -rc; my <= uy; my += ms) {
          if (overlap(mx, my, mk, mk, ux, uy, uw, uh) + overlap(mx, my, mk, mk, lx, ly, lw, lh) > 0 || boxMargin(mx, my, mk, mk, dep) < EDGE_MM) continue;
          double g = c[0] * 1000 + Math.min(gap(mx, my, mk, mk, ux, uy, uw, uh, d), gap(mx, my, mk, mk, lx, ly, lw, lh, d)) * 10 + (mx - my) * 0.001;
          if (g > far) { far = g; best = new double[] { ux, uy, lx, ly, mx, my }; }
        }
      }
    }
    if (best == null) {   // still none (the Labels view's large labels with a Leader): the marker may lie over the Leader's edge, as little as it can, never over the unit
      double least = 1e18;
      for (int i = 0; i < cands.size() && (i < 400 || best == null); i += i < 400 ? 1 : 7) {   // past the best 400 (sampled) only if none fits yet
        double[] c = cands.get(i); double ux = c[2], uy = c[3], lx = c[4], ly = c[5];
        for (double mx = ux - uw / 2 - mk; mx <= ux + uw / 2 + mk; mx += 0.5) for (double my = -rc; my <= rc; my += 0.5) {
          if (overlap(mx, my, mk, mk, ux, uy, uw, uh) > 0 || boxMargin(mx, my, mk, mk, dep) < EDGE_MM) continue;
          double o = overlap(mx, my, mk, mk, lx, ly, lw, lh) * 1000 - c[0] * 100 + (my - mx) * 0.001;
          if (o < least) { least = o; best = new double[] { ux, uy, lx, ly, mx, my }; }
        }
      }
    }
    if (best == null) {   // and none even so (a large label with a Leader in the Labels view: no 13 mm left clear in the hex): the marker over as little of the two as it can
      double least = 1e18;
      for (int i = 0; i < cands.size(); i += Math.max(1, cands.size() / 200)) {
        double[] c = cands.get(i); double ux = c[2], uy = c[3], lx = c[4], ly = c[5];
        for (double mx = -HEX_MM / 2; mx <= HEX_MM / 2; mx += 0.5) for (double my = -rc; my <= rc; my += 0.5) {
          if (boxMargin(mx, my, mk, mk, dep) < EDGE_MM) continue;
          double o = overlap(mx, my, mk, mk, ux, uy, uw, uh) * 3 + overlap(mx, my, mk, mk, lx, ly, lw, lh) - c[0] * 1500;   // the Leader showing counts most
          if (o < least) { least = o; best = new double[] { ux, uy, lx, ly, mx, my }; }
        }
      }
    }
    if (best == null) throw new IllegalStateException("no places for " + what);
    // worked out with the Leader on the left, then turned round: he stands on the right (Mark 16:54, from CCN v5.1)
    return new Places(new Point2D.Double(-best[0], best[1]), new Point2D.Double(-best[2], best[3]), new Point2D.Double(-best[4], best[5]));
  }

  /** A label on a block (One block / Counters, every game) leaves this even margin of the block's own colour on all
   *  four sides, at real scale, whatever the block's size; the label has no outline of its own there (Mark, 30 Dec 2026,
   *  18:30: "labels should fill the block with a standard margin - there is no required for the label outline in this
   *  case, the margin should be real-scale 1mm around"). Replaces the 86% rule ({@link #STICKER}). */
  public static final double BLOCK_MARGIN_MM = 1.0;
  /** The label's size on a block face of w x h mm: the face less {@link #BLOCK_MARGIN_MM} all round. */
  public static double[] labelOnBlockMm(double wMm, double hMm) { return new double[] { wMm - 2 * BLOCK_MARGIN_MM, hMm - 2 * BLOCK_MARGIN_MM }; }
  /** The same in board units, as x, y, w, h inside a face at faceX, faceY of faceW x faceH units. */
  public static double[] labelOnBlock(double faceX, double faceY, double faceW, double faceH, double unitsPerMm) {
    double m = BLOCK_MARGIN_MM * unitsPerMm; return new double[] { faceX + m, faceY + m, faceW - 2 * m, faceH - 2 * m };
  }
  /** A sticker made ready for a block's face of wMm x hMm (less the margin): any frame printed in its art taken off (an
   *  even band of one colour round all four sides), and fitted without ever stretching the picture: a square portrait on
   *  a tall face fills it, trimmed evenly at the sides (as on the tall Leader blocks); a picture whose shape is near the
   *  face's (within a fifth) is fitted whole and its own edge colours carried out to the face's shape. */
  public static BufferedImage onBlock(BufferedImage sticker, double wMm, double hMm) {
    double[] lm = labelOnBlockMm(wMm, hMm);
    BufferedImage in = unframed(sticker);
    int iw = in.getWidth(), ih = in.getHeight();
    double want = lm[0] / lm[1], have = iw / (double) ih;
    int W = Math.max(60, Math.max(iw, ih) * 2), H = (int) Math.round(W / want);
    BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    if (Math.abs(have / want - 1) > 0.2) {   // trimmed evenly: cover the face
      double k = Math.max(W / (double) iw, H / (double) ih); int dw = (int) Math.ceil(iw * k), dh = (int) Math.ceil(ih * k);
      g.drawImage(in, (W - dw) / 2, (H - dh) / 2, dw, dh, null);
    } else {   // whole, its edges carried out
      double k = Math.min(W / (double) iw, H / (double) ih); int dw = (int) Math.round(iw * k), dh = (int) Math.round(ih * k);
      int x = (W - dw) / 2, y = (H - dh) / 2;
      if (y > 0) { g.drawImage(in, x, 0, x + dw, y + 1, 0, 0, iw, 1, null); g.drawImage(in, x, y + dh - 1, x + dw, H, 0, ih - 1, iw, ih, null); }
      if (x > 0) { g.drawImage(in, 0, 0, x + 1, H, 0, 0, 1, ih, null); g.drawImage(in, x + dw - 1, 0, W, H, iw - 1, 0, iw, ih, null); }
      g.drawImage(in, x, y, dw, dh, null);
    }
    g.dispose();
    return out;
  }
  /** The sticker without a frame printed round it: a band of one colour, the same width on all four sides, at most a
   *  tenth of the picture. A sticker with no such band comes back as it is. */
  public static BufferedImage unframed(BufferedImage art) {
    int f = frameWidth(art), w = art.getWidth(), h = art.getHeight();
    if (f <= 0 || f > Math.min(w, h) / 10) return art;
    Color l = new Color(art.getRGB(f / 2, h / 2), true), t = new Color(art.getRGB(w / 2, f / 2), true),
        r = new Color(art.getRGB(w - 1 - f / 2, h / 2), true), b = new Color(art.getRGB(w / 2, h - 1 - f / 2), true);
    for (Color c : new Color[] { t, r, b })
      if (Math.abs(c.getRed() - l.getRed()) + Math.abs(c.getGreen() - l.getGreen()) + Math.abs(c.getBlue() - l.getBlue()) > 60) return art;
    return art.getSubimage(f, f, w - 2 * f, h - 2 * f);
  }

  /** The width of a frame drawn into a sticker's art (pixels, 0 if none): a band of one colour along its edge. */
  public static int frameWidth(BufferedImage art) {
    int w = art.getWidth(), h = art.getHeight(), y = h / 2, c = art.getRGB(0, y), n = 0;
    Color c0 = new Color(c, true);
    if (c0.getAlpha() < 200) return 0;
    while (n < w / 4) {
      Color p = new Color(art.getRGB(n, y), true);
      if (Math.abs(p.getRed() - c0.getRed()) + Math.abs(p.getGreen() - c0.getGreen()) + Math.abs(p.getBlue() - c0.getBlue()) >= 60) break;
      n++;
    }
    return n >= w / 4 ? 0 : n;
  }

  /** A Leader's sticker on his tall face. Its own frame (if framed) is taken off and drawn again frameMm wide, the width
   *  of his army's unit frames (Mark 16:46: "so that outline border is same size as for normal blocks"); a square
   *  portrait fills the face, cropped at the sides; tall art (Samurai Battles) keeps all of its picture. Unframed
   *  stickers (Napoleonics) lose any line drawn into the art, so the game's edge is the same on every label. */
  public static BufferedImage tallFace(BufferedImage sticker, Kind k, boolean framed, Color fill, double frameMm) {
    int fw = frameWidth(sticker);
    Color edge = fill;
    if (framed && fw > 0) edge = new Color(sticker.getRGB(Math.max(0, fw / 2), sticker.getHeight() / 2));
    BufferedImage inner = fw > 0 ? sticker.getSubimage(fw, fw, sticker.getWidth() - 2 * fw, sticker.getHeight() - 2 * fw) : sticker;
    int w = Math.max(60, Math.min(inner.getWidth(), inner.getHeight()) * 3), h = (int) Math.round(w * k.hMm / k.wMm);
    int fr = framed ? Math.max(1, (int) Math.round(w * frameMm / k.wMm)) : 0;
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    if (edge != null && edge.getAlpha() > 0) { g.setColor(new Color(edge.getRed(), edge.getGreen(), edge.getBlue())); g.fillRect(0, 0, w, h); }
    int iw = w - 2 * fr, ih = h - 2 * fr, sw = inner.getWidth(), sh = inner.getHeight();
    if (Math.abs((double) sw / sh - 1) < 0.05) {
      double sc = Math.max((double) iw / sw, (double) ih / sh), cw = iw / sc, ch = ih / sc;
      int sx = (int) Math.round((sw - cw) / 2);
      g.drawImage(inner, fr, fr, fr + iw, fr + ih, sx, 0, (int) Math.round(sx + cw), (int) Math.round(ch), null);
    } else g.drawImage(inner, fr, fr, iw, ih, null);
    g.dispose();
    return out;
  }
  /** The frame width a game's unit stickers carry (mm), from one of its unit stickers at its size. */
  public static double frameMm(BufferedImage unitSticker, Kind unit) {
    return frameWidth(unitSticker) * unit.wMm / unitSticker.getWidth();
  }

  /** Napoleonics' army-colour border round a label at (x, y, w, h), in board units. */
  public static void border(Graphics2D g, Color army, double x, double y, double w, double h, double unitsPerMm) {
    double b = BORDER_MM * unitsPerMm;
    Stroke old = g.getStroke(); Color oc = g.getColor();
    g.setColor(army); g.setStroke(new BasicStroke((float) b, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
    g.draw(new java.awt.geom.Rectangle2D.Double(x + b / 2, y + b / 2, w - b, h - b));
    g.setStroke(old); g.setColor(oc);
  }

  /** The strength's disc (mm): Napoleonics' small black disc with its white number, the standard in the multi-block
   *  (Blocks) and Figures views, on the board and on the edge (Mark, 30 Dec 2026: "let's make the existing small number
   *  icon standard", then 17:38: "that's fine for the multi block format. keep to the other labelling for single label
   *  and block displays"); Labels and One block keep Medieval's numeral ({@link #numeralOn}). */
  public static final double STRENGTH_MM = 7.5;
  /** The strength on a piece whose face (its picture) ends at cornerX, cornerY (its lower right corner), in board units. */
  public static void strengthBadge(Graphics2D g, int n, double cornerX, double cornerY, double unitsPerMm) {
    double d = STRENGTH_MM * unitsPerMm;
    strengthDisc(g, String.valueOf(n), cornerX - 0.33 * d, cornerY - 0.5 * d, d);
  }
  /** The small black disc of diameter d centred at cx, cy, its number white and bold. */
  public static void strengthDisc(Graphics2D g0, String t, double cx, double cy, double d) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(0, 0, 0, 170)); g.fill(new java.awt.geom.Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d));
    g.setFont(new Font("SansSerif", Font.BOLD, Math.max(6, (int) Math.round(d * 2 / 3))));
    FontMetrics fm = g.getFontMetrics(); g.setColor(Color.WHITE);
    g.drawString(t, (float) (cx - fm.stringWidth(t) / 2.0), (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0));
    g.dispose();
  }
  /** Medieval's strength numeral (0.0.70): black, bold, a white edge, centred on its place at the face's lower right
   *  ({@link #numeralAt}); faceH = the face's height in board units. */
  public static void numeral(Graphics2D g0, int n, double faceCx, double faceCy, double faceW, double faceH) {
    Point2D at = numeralAt(faceCx, faceCy, faceW, faceH);
    numeralCentred(g0, n, at.getX(), at.getY(), faceH * 0.30);
  }
  static void numeralCentred(Graphics2D g0, int n, double cx, double cy, double h) {
    Point2D at = new Point2D.Double(cx, cy);
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    Font f = new Font("SansSerif", Font.BOLD, 100);
    TextLayout tl = new TextLayout(String.valueOf(n), f, g.getFontRenderContext());
    java.awt.geom.Rectangle2D b = tl.getBounds();
    double s = h / Math.max(1, b.getHeight());
    AffineTransform t = new AffineTransform();
    t.translate(at.getX() - b.getCenterX() * s, at.getY() - b.getCenterY() * s); t.scale(s, s);
    Shape sh = tl.getOutline(t);
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) Math.max(1.6, h * 0.24), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(sh);
    g.setColor(new Color(10, 10, 10)); g.fill(sh);
    g.dispose();
  }
  /** The strength in the Labels and One block views: Medieval's numeral on a sticker whose picture (inside any frame
   *  drawn into its art) is at picX, picY, picW, picH, at the same distance from the picture's lower right corner in
   *  every game (Mark 16:48), as on Ancients' framed stickers. faceH = the height of the face it stands on (the label
   *  in Labels, the block in One block); onBlock = One block. The small black disc is the multi-block (and Figures)
   *  view's (Mark, 30 Dec 2026, 17:38: "that's fine for the multi block format. keep to the other labelling for single
   *  label and block displays").
   *  @deprecated since v0.199.0 the numeral is one size on every piece: {@link #numeralMm}. */
  @Deprecated
  public static void numeralOn(Graphics2D g, int n, double picX, double picY, double picW, double picH, double faceH, boolean onBlock) {
    double gap = faceH * (onBlock ? 0.071 : 0.133);
    numeralCentred(g, n, picX + picW - gap, picY + picH - gap - faceH * 0.01, faceH * 0.30);
  }
  /** The strength numeral's one size and its gap from the picture's lower right corner, at real scale, on every piece in
   *  every game (Mark, 30 Dec 2026, 19:06: "shouldn't the strength number labels be at a fixed size?"; 19:25: "the
   *  multi-block may as well use the same form of strength number label as single block. placed on the front-right
   *  block"). */
  public static final double NUMERAL_MM = 6.3, NUMERAL_GAP_MM = 1.5;
  /** The strength in Labels, One block and the multi-block view: Medieval's numeral, {@link #NUMERAL_MM} high, its centre
   *  {@link #NUMERAL_GAP_MM} in from the lower right corner of the picture at picX, picY, picW, picH (inside any frame;
   *  on a block, the label's rect from {@link #labelOnBlock}). Multi-block: on the front block, the front-right one
   *  when two stand side by side. */
  public static void numeralMm(Graphics2D g, int n, double picX, double picY, double picW, double picH, double unitsPerMm) {
    double gap = NUMERAL_GAP_MM * unitsPerMm;
    numeralCentred(g, n, picX + picW - gap, picY + picH - gap - 0.2 * unitsPerMm, NUMERAL_MM * unitsPerMm);
  }
  /** The unit's code in the Labels view (LN, HC, FA...), one size on every label of every type: the strength numeral's
   *  form, black and bold with a white edge, no box (Mark, 31 Dec 2026, 22:21 "how about the same approach as for the
   *  strength label?", 22:24 "increase font size 1.5x", 22:26 fixed across all unit types; about as tall as the
   *  classic module's code). */
  public static final double CODE_MM = 5.7;
  /** The code centred at cx, cy (board units), its capitals {@link #CODE_MM} high. */
  public static void codeMm(Graphics2D g0, String code, double cx, double cy, double unitsPerMm) {
    if (code == null || code.isEmpty()) return;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Font f = new Font("SansSerif", Font.BOLD, 100);
    TextLayout cap = new TextLayout("H", f, g.getFontRenderContext()), tl = new TextLayout(code, f, g.getFontRenderContext());
    double h = CODE_MM * unitsPerMm, s = h / Math.max(1, cap.getBounds().getHeight());   // capital height, so every code is the same size
    java.awt.geom.Rectangle2D b = tl.getBounds(), cb = cap.getBounds();
    AffineTransform t = new AffineTransform();
    t.translate(cx - b.getCenterX() * s, cy - cb.getCenterY() * s); t.scale(s, s);
    Shape sh = tl.getOutline(t);
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) Math.max(1.6, h * 0.24), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(sh);
    g.setColor(new Color(10, 10, 10)); g.fill(sh);
    g.dispose();
  }
  /** The numeral's centre: at the lower right of the face. */
  public static Point2D numeralAt(double faceCx, double faceCy, double faceW, double faceH) {
    return new Point2D.Double(faceCx + faceW * 0.31, faceCy + faceH * 0.30);
  }
}
