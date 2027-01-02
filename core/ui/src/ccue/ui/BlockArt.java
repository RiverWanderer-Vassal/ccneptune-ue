// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;

/**
 * A block's picture made from its classic sticker art, the same in every game (Mark, 2 Jan 2027, asking why Medieval had
 * its own block-look code after its red blocks stood flat, like cards, since 0.0.133). From Medieval's BoardCanvas
 * (relabel, stickerFace, shadeDepth; PR 286) and Ancients' Leader block (PR 253).
 *
 * <ul>
 * <li>{@link #frame}: the sticker's frame colour (its left edge, half way down).</li>
 * <li>{@link #top} and {@link #side}: the block's top lit and its right side shaded from that colour, by mixing with
 *     white ({@link #TOP_LIGHT}) and black ({@link #SIDE_DARK}). {@code Color.brighter()} leaves a pure red as it is,
 *     and the art itself draws a red sticker's top and side barely apart from its face.</li>
 * <li>{@link #stickerFace}: the picture inside the frame.</li>
 * <li>{@link #relabel}: the art's face, top and side found from its clear corners (never by colour: matching the
 *     frame's colour ran a red block's face over its top and side), the face filled with the frame colour, the picture
 *     refitted to it less 1 mm, and the top and side recoloured ({@link #top}, {@link #side}), dark outline pixels kept.</li>
 * <li>{@link #leaderBlock}: a Leader's block in his own sticker's colours, shaded by the same rule, so he matches the
 *     unit beside him (before, core's classic block darkened his side to 72%).</li>
 * <li>{@link #patterned}: a dotted frame (Spartans, silver Greeks) is kept as drawn, its top and side shaded from the
 *     army's frame colour ({@link #armyFrame}), never from its own paler top band (coordinator, 2 Jan 2027).</li>
 * <li>{@link #check}: every sticker keeps a lit top and a shaded side, and every Leader's shading matches his army's
 *     units'; games run it on their art in every army colour (register blockArt.check).</li>
 * </ul>
 */
public final class BlockArt {
  private BlockArt() {}

  /** The top: the frame colour mixed this far with white. */
  public static final double TOP_LIGHT = 0.45;
  /** The side: the frame colour mixed this far with black. */
  public static final double SIDE_DARK = 0.40;
  /** A Leader's top and side may differ from his army's units' by at most this sum of RGB differences. */
  public static final int LEADER_MATCH = 24;

  public static Color mix(Color a, Color b, double t) {
    return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
        (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }
  public static Color top(Color frame) { return mix(frame, Color.WHITE, TOP_LIGHT); }
  public static Color side(Color frame) { return mix(frame, Color.BLACK, SIDE_DARK); }
  /** The sticker's frame colour: its left edge, half way down. */
  public static Color frame(BufferedImage art) {
    // the commonest colour down the left edge of the face; where that edge is patterned (the Spartans' and some Greeks'
    // dotted frames), the commonest colour of the block's top band, which the art draws plain
    int w = art.getWidth(), h = art.getHeight();
    int[] edge = commonest(art, 1, h / 5, 1, h - 2);
    if (edge != null && edge[1] * 10 >= edge[2] * 7) return new Color(edge[0]);
    int[] edge2 = commonest(art, 2, h / 5, 3, h - 2);   // the art's outermost column antialiased
    if (edge2 != null && edge2[1] * 10 >= edge2[2] * 7) return new Color(edge2[0]);
    int[] top = commonest(art, w / 4, 1, w * 3 / 4, Math.max(2, h / 12));
    return top != null ? new Color(top[0]) : new Color(art.getRGB(1, h / 2) & 0xffffff);
  }
  /** The median solid, not dark colour in a box: {colour, how many lie within 30 of it, all counted}, or null. */
  private static int[] commonest(BufferedImage art, int x0, int y0, int x1, int y1) {
    List<Integer> r = new ArrayList<>(), g = new ArrayList<>(), b = new ArrayList<>(), ps = new ArrayList<>();
    for (int y = Math.max(0, y0); y <= Math.min(art.getHeight() - 1, y1); y++) for (int x = Math.max(0, x0); x <= Math.min(art.getWidth() - 1, x1); x++) {
      int p = art.getRGB(x, y); if ((p >>> 24) < 200 || dark(p)) continue;
      r.add((p >> 16) & 255); g.add((p >> 8) & 255); b.add(p & 255); ps.add(p);
    }
    if (ps.isEmpty()) return null;
    java.util.Collections.sort(r); java.util.Collections.sort(g); java.util.Collections.sort(b);
    int m = (r.get(r.size() / 2) << 16) | (g.get(g.size() / 2) << 8) | b.get(b.size() / 2), near = 0;
    for (int p : ps) if (dist(p, m) <= 30) near++;
    return new int[] { m, near, ps.size() };
  }
  /**
   * Whether the sticker's frame is patterned (the Spartans' and the silver Greeks' dotted frames): no one colour holds
   * 70% of its left edge. {@link #relabel} keeps such a frame as the art draws it, since it sets those units apart, and
   * shades the top and side from the army's own frame colour ({@link #armyFrame}).
   */
  public static boolean patterned(BufferedImage art) {
    int h = art.getHeight();
    int[] e1 = commonest(art, 1, h / 5, 1, h - 2), e2 = commonest(art, 2, h / 5, 3, h - 2);
    return !(e1 != null && e1[1] * 10 >= e1[2] * 7) && !(e2 != null && e2[1] * 10 >= e2[2] * 7);
  }
  /** An army's frame colour: the one most of its plain-framed stickers share (within 30), or null when none is plain. */
  public static Color armyFrame(java.util.Collection<BufferedImage> stickers) {
    List<Color> fs = new ArrayList<>();
    for (BufferedImage im : stickers) if (hasBlock(im) && !patterned(im)) fs.add(frame(im));
    Color best = null; int bestN = 0;
    for (Color f : fs) { int n = 0; for (Color o : fs) if (dist(f, o) <= 30) n++; if (n > bestN) { bestN = n; best = f; } }
    return best;
  }
  public static int dist(int p, int c) {
    return Math.abs(((p >> 16) & 255) - ((c >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((c >> 8) & 255)) + Math.abs((p & 255) - (c & 255));
  }
  public static int dist(Color a, Color b) { return dist(a.getRGB(), b.getRGB()); }

  /** Whether the art draws a block round its sticker (its top-left corner clear, where the block's top slants away). */
  public static boolean hasBlock(BufferedImage art) { return art != null && art.getWidth() >= 40 && (art.getRGB(1, 1) >>> 24) <= 8; }

  /**
   * The picture inside the sticker's frame (a subimage of the art), or null when none is found. The art's top and side
   * bands count as frame too, so the picture alone fills a Leader's block.
   */
  public static BufferedImage stickerFace(BufferedImage im) {
    if (im == null || im.getWidth() < 40) return null;
    int w = im.getWidth(), h = im.getHeight(), c = im.getRGB(1, h / 2), t0 = im.getRGB(w / 2, 2);
    final int t = dist(t0, c) < 120 ? t0 : c;
    IntPredicate pic = p -> ((p >>> 24) > 200) && blendDist(p, c, t) >= 40;   // the bevel between frame and top is frame too
    IntPredicate row = y -> { int n = 0, a0 = (int) (w * 0.15), a1 = (int) (w * 0.7); for (int x = a0; x < a1; x++) if (pic.test(im.getRGB(x, y))) n++; return n > (a1 - a0) / 2; };
    IntPredicate col = x -> { int n = 0, a0 = (int) (h * 0.3), a1 = (int) (h * 0.8); for (int y = a0; y < a1; y++) if (pic.test(im.getRGB(x, y))) n++; return n > (a1 - a0) / 2; };
    int top = 0, bot = h - 1, left = 0, right = w - 1;
    while (top < h / 2 && !row.test(top)) top++;
    while (bot > h / 2 && !row.test(bot)) bot--;
    while (left < w / 2 && !col.test(left)) left++;
    while (right > w / 2 && !col.test(right)) right--;
    if (top >= h / 2 || bot <= h / 2 || left >= w / 2 || right <= w / 2 || right - left < w / 2 || bot - top < h / 2) return null;
    return im.getSubimage(left, top, right - left + 1, bot - top + 1);
  }

  /** How far a colour lies from the nearest blend of two colours. */
  static int blendDist(int p, int a, int b) {
    int best = Integer.MAX_VALUE;
    for (int i = 0; i <= 16; i++) { double t = i / 16.0;
      int m = ((int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t) << 16)
          | ((int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t) << 8)
          | (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
      best = Math.min(best, dist(p, m)); }
    return best;
  }

  private static final Map<String, BufferedImage> RELABELLED = new ConcurrentHashMap<>();
  /** {@link #relabel}, kept per picture and kind. */
  public static BufferedImage relabelled(BufferedImage im, PieceSizes.Kind k) { return relabelled(im, k, null); }
  /** {@link #relabel(BufferedImage, PieceSizes.Kind, Color)}, kept per picture, kind and army colour. */
  public static BufferedImage relabelled(BufferedImage im, PieceSizes.Kind k, Color army) {
    if (im == null || im.getWidth() < 40) return im;
    return RELABELLED.computeIfAbsent(System.identityHashCode(im) + "/" + k + "/" + (army == null ? "-" : Integer.toHexString(army.getRGB())), key -> relabel(im, k, army));
  }

  /**
   * The art with its picture refitted to the face less 1 mm of the frame colour on every side, no outline of its own
   * (core v0.198.1), and the block's top and side in {@link #top} and {@link #side}. The art itself when no face is found.
   */
  public static BufferedImage relabel(BufferedImage im, PieceSizes.Kind k) { return relabel(im, k, null); }
  /**
   * {@link #relabel(BufferedImage, PieceSizes.Kind)} with the army's frame colour ({@link #armyFrame}). A patterned frame
   * ({@link #patterned}) keeps its face as the art draws it, dots and all, and takes its top and side from the army's
   * colour (its own where no army colour is given); a plain frame takes them from its own colour.
   */
  public static BufferedImage relabel(BufferedImage im, PieceSizes.Kind k, Color army) {
    if (!hasBlock(im)) return im;
    int w = im.getWidth(), h = im.getHeight(), c = frame(im).getRGB();
    int[] g = geometry(im);
    if (g == null) return im;
    int ft = g[0], fr = w - 1 - g[1], fl = 0, fb = g[3], fw = fr - fl + 1, fh = fb - ft + 1;
    if (fw < w / 2 || fh < h / 2) return im;
    if (patterned(im)) {   // the face as drawn; only the top and side shaded
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D q = out.createGraphics(); q.drawImage(im, 0, 0, null); q.dispose();
      shadeDepth(out, army != null ? army : new Color(c), fl, ft, fr, fb);
      return out;
    }
    BufferedImage pic = stickerFace(im);
    if (pic != null && (pic.getWidth() >= fw || pic.getHeight() >= fh)) pic = null;   // the frame's pattern taken for picture
    if (pic == null) {   // a patterned frame (Spartan dots, Templar crosses): the face less its frame, measured at the middle
      int in = 0; while (in < fw / 4 && dist(im.getRGB(fl + in, (ft + fb) / 2), c) < 60) in++;
      if (in < 3) in = Math.max(3, (int) Math.round(fw * 0.12));
      pic = im.getSubimage(fl + in, ft + in, Math.max(1, fw - 2 * in), Math.max(1, fh - 2 * in));
    }
    double m = fw / k.wMm;   // 1 mm in the art's pixels
    BufferedImage lab = PieceSizes.onBlock(pic, k.wMm, k.wMm * fh / (double) fw);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D q = out.createGraphics();
    q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    q.drawImage(im, 0, 0, null);
    q.dispose();
    int face = c & 0xffffff;
    for (int y = ft; y <= fb; y++) for (int x = fl; x <= fr; x++) {   // the face in the frame's colour, its outline kept
      int p = out.getRGB(x, y), a = p >>> 24; if (a < 8) continue;
      if (dark(p) && (x - fl < 3 || fr - x < 3 || y - ft < 3 || fb - y < 3)) continue;
      out.setRGB(x, y, (a << 24) | face);
    }
    shadeDepth(out, new Color(c), fl, ft, fr, fb);
    q = out.createGraphics();
    q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    q.drawImage(lab, (int) Math.round(fl + m), (int) Math.round(ft + m), (int) Math.round(fw - 2 * m), (int) Math.round(fh - 2 * m), null);
    q.dispose();
    return out;
  }
  /** The classic block art's top band height and side band width, from its clear corners: the face starts where the
   *  left edge turns solid, and the side ends where the bottom row does. Null if the art has no such corners. */
  static int[] geometry(BufferedImage im) {
    int w = im.getWidth(), h = im.getHeight();
    int r = w - 1; while (r > w / 2 && !opaqueCol(im, r)) r--;   // some art has a clear margin at its right or foot
    int b = h - 1; while (b > h / 2 && !opaqueRow(im, b)) b--;
    int top = 0; while (top < h / 3 && (im.getRGB(1, top) >>> 24) < 128) top++;
    int y = b; while (y > b - h / 3 && (im.getRGB(r - 1, y) >>> 24) < 128) y--;   // the side's slant at the bottom right
    int side = b - y;
    if (top < 2 || side < 2 || top >= h / 3 || side >= w / 3) return null;
    return new int[] { top, side + (w - 1 - r), r, b };
  }
  private static boolean opaqueCol(BufferedImage im, int x) { for (int y = 0; y < im.getHeight(); y++) if ((im.getRGB(x, y) >>> 24) >= 128) return true; return false; }
  private static boolean opaqueRow(BufferedImage im, int y) { for (int x = 0; x < im.getWidth(); x++) if ((im.getRGB(x, y) >>> 24) >= 128) return true; return false; }
  private static boolean dark(int p) { return ((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255) < 120; }

  /** The art's top (above the face) and side (right of it) recoloured: {@link #top}, {@link #side}; dark outline pixels stay. */
  static void shadeDepth(BufferedImage out, Color c, int fl, int ft, int fr, int fb) {
    int top = top(c).getRGB() & 0xffffff, side = side(c).getRGB() & 0xffffff;
    for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
      if (y >= ft && x <= fr) continue;   // the face
      int p = out.getRGB(x, y), a = p >>> 24; if (a < 8) continue;
      if (dark(p)) continue;   // outline
      boolean isTop = y < ft && (x <= fr || (x - fr) < (ft - y));
      out.setRGB(x, y, (a << 24) | (isTop ? top : side));
    }
  }

  /**
   * A Leader's block (One block, his tall block): its shadow on the table, the face in his sticker's frame colour, the top
   * and right side shaded from it by the same rule as his units' ({@link #top}, {@link #side}). The game draws his
   * portrait on the face afterwards.
   */
  public static void leaderBlock(Graphics2D g0, BufferedImage leaderArt, double x, double y, double w, double h, double dep) {
    Color face = leaderArt == null ? Color.GRAY : frame(leaderArt);
    block(g0, face, x, y, w, h, dep);
  }
  /** A block in one colour, its top and side shaded by the rule, with its shadow. */
  public static void block(Graphics2D g0, Color face, double x, double y, double w, double h, double dep) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    double so = Math.max(2, w * 0.04);
    Path2D sh = new Path2D.Double();
    sh.moveTo(x + so, y + so); sh.lineTo(x + dep + so, y - dep + so); sh.lineTo(x + w + dep + so, y - dep + so);
    sh.lineTo(x + w + dep + so, y + h - dep + so); sh.lineTo(x + w + so, y + h + so); sh.lineTo(x + so, y + h + so); sh.closePath();
    g.setColor(new Color(0, 0, 0, 90)); g.fill(sh);
    Path2D tp = new Path2D.Double(); tp.moveTo(x, y); tp.lineTo(x + dep, y - dep); tp.lineTo(x + w + dep, y - dep); tp.lineTo(x + w, y); tp.closePath();
    Path2D sp = new Path2D.Double(); sp.moveTo(x + w, y); sp.lineTo(x + w + dep, y - dep); sp.lineTo(x + w + dep, y + h - dep); sp.lineTo(x + w, y + h); sp.closePath();
    g.setColor(top(face)); g.fill(tp); g.setColor(side(face)); g.fill(sp);
    g.setColor(face); g.fill(new Rectangle2D.Double(x, y, w, h));
    g.dispose();
  }

  /**
   * The checks for a game's art: every unit sticker drawn as a block keeps a lit top and a shaded side after
   * {@link #relabel}, apart from its face; and every Leader's block ({@link #leaderBlock}) is shaded as his army's units.
   * @param units   each army's (or army colour's) unit stickers, by a name for the report
   * @param leaders each army's Leader stickers, by the same army names
   * @return faults, empty when all pass
   */
  public static List<String> check(Map<String, Map<String, BufferedImage>> units, Map<String, Map<String, BufferedImage>> leaders, PieceSizes.Kind k) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, Map<String, BufferedImage>> army : units.entrySet()) {
      Color af = armyFrame(army.getValue().values());
      for (Map.Entry<String, BufferedImage> e : army.getValue().entrySet()) {
        BufferedImage im = e.getValue();
        if (!hasBlock(im)) continue;
        BufferedImage o = relabel(im, k, af);
        int w = im.getWidth(), h = im.getHeight();
        boolean pat = patterned(im);
        Color c = pat && af != null ? af : frame(im), t = top(c), s = side(c);
        if (pat && af == null) out.add(army.getKey() + " " + e.getKey() + ": patterned frame, and no plain-framed unit of its army to take the colour from");
        if (pat) {   // the patterned frame survives: the face as the art draws it
          int[] g = geometry(im); int same = 0, all = 0;
          if (g != null) for (int y = g[0]; y <= g[3]; y++) for (int x = 0; x <= w - 1 - g[1]; x++) { all++; if (o.getRGB(x, y) == im.getRGB(x, y)) same++; }
          if (all > 0 && same * 100 < all * 99) out.add(army.getKey() + " " + e.getKey() + ": patterned frame not kept (" + same + " of " + all + " face pixels as drawn)");
        }
        int tp = o.getRGB(w / 2, (int) (h * 0.05)), sp = o.getRGB((int) (w * 0.95), h / 2);
        if (o == im) out.add(army.getKey() + " " + e.getKey() + ": not a classic block sticker (no clear corners)");
        else if (dist(tp, t.getRGB()) >= 12) out.add(army.getKey() + " " + e.getKey() + ": top " + hex(tp) + ", should be " + hex(t.getRGB()));
        else if (dist(sp, s.getRGB()) >= 12) out.add(army.getKey() + " " + e.getKey() + ": side " + hex(sp) + ", should be " + hex(s.getRGB()));
        if (dist(s, c) <= 40) out.add(army.getKey() + " " + e.getKey() + ": side too close to the face");
        if (dist(t, c) <= 40 && c.getRed() + c.getGreen() + c.getBlue() <= 600) out.add(army.getKey() + " " + e.getKey() + ": top too close to the face");
      }
    }
    for (Map.Entry<String, Map<String, BufferedImage>> army : leaders.entrySet()) {
      Map<String, BufferedImage> us = units.get(army.getKey());
      List<Color> frames = new ArrayList<>();   // an army may field units in several colours (Crusaders, Lancastrians): his block matches one of them
      if (us != null) for (BufferedImage im : us.values()) if (im != null && im.getWidth() >= 40 && !patterned(im)) frames.add(frame(im));
      for (Map.Entry<String, BufferedImage> e : army.getValue().entrySet()) {
        if (e.getValue() == null || e.getValue().getWidth() < 40) continue;
        if (frames.isEmpty()) { out.add(army.getKey() + " " + e.getKey() + ": no unit of his army to match"); continue; }
        Color lf = frame(e.getValue()), best = frames.get(0);
        for (Color f : frames) if (dist(top(lf), top(f)) + dist(side(lf), side(f)) < dist(top(lf), top(best)) + dist(side(lf), side(best))) best = f;
        if (dist(top(lf), top(best)) > LEADER_MATCH || dist(side(lf), side(best)) > LEADER_MATCH)
          out.add(army.getKey() + " " + e.getKey() + ": Leader shaded " + hex(top(lf).getRGB()) + "/" + hex(side(lf).getRGB()) + ", nearest of his army's units " + hex(top(best).getRGB()) + "/" + hex(side(best).getRGB()));
      }
    }
    return out;
  }
  private static String hex(int p) { return String.format("#%06x", p & 0xffffff); }
}
