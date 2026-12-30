package ccue.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How a Leader is shown on the battlefield, chosen per game by the art it has (Mark, 29 Dec 2026: "those can be core too
 * - with a presentation option - per module design - standard or block, that depends on available art"):
 * <ul>
 * <li>{@link Look#STANDARD}: his head in a round medal of his army's colour carried on a staff with two ribbons (Ancients'
 * figures-view badge, Medieval 0.0.114 in every view), sized from the unit block: {@link #ATTACHED} of a block's width
 * when with a unit, {@link #ALONE} on his own; a crown or other rank marker {@link #CROWN} of the medal, above it.</li>
 * <li>{@link Look#BLOCK}: his own block, a full block standing behind the unit (Napoleonics; core
 * {@link StandingBlocks} gives his place on the ground).</li>
 * </ul>
 * A standard stands beside the unit's blocks where the hex has room ({@link StandingBlocks#leaderBeside}); else behind
 * them, its staff long enough that the medal is wholly above their tops ({@link #stand}), his name to its side
 * ({@link #name}).
 * Tilted, both follow the board's perspective: draw in the hex's upright graphics at the scale
 * {@link StandingBlocks#standOn} gives for his place (further back, smaller).
 */
public final class LeaderMark {
  private LeaderMark() { }

  public enum Look { STANDARD, BLOCK }

  /** The medal's diameter for a unit block width of 1: with a unit, and alone (Medieval's ratios, Mark 29 Dec 2026:
   *  "sized as in Ancients ... relative to the block size"). */
  public static final double ATTACHED = 0.76, ALONE = 1.04;
  /** A crown or rank marker's size for a medal of 1 (Medieval's Royalty crown). */
  public static final double CROWN = 0.8;

  /** The medal's diameter beside a unit block w wide. */
  public static double medal(double blockW, boolean attached) { return blockW * (attached ? ATTACHED : ALONE); }

  private static final Map<Object, BufferedImage> FACES = new ConcurrentHashMap<>();

  /** The portrait inside a Leader picture's bevel as a disc (cached by key): inset is the bevel's share of the width
   *  on each side (Ancients' blocks: 0.11). */
  public static BufferedImage face(Object key, BufferedImage im, double inset) {
    return FACES.computeIfAbsent(key, k -> {
      int n = 160, in = (int) Math.round(im.getWidth() * inset), w = Math.max(1, Math.min(im.getWidth(), im.getHeight()) - 2 * in);
      BufferedImage o = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB); Graphics2D q = o.createGraphics();
      q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      q.setClip(new Ellipse2D.Double(0, 0, n, n)); q.drawImage(im, 0, 0, n, n, in, in, in + w, in + w, null); q.dispose();
      return o;
    });
  }

  /**
   * The standard: the medal centred on (x, y), dia across, the staff hanging below it with a gilt crossbar and two
   * swallow-tailed ribbons of the army's colour, its shadow on the ground. face: from {@link #face} (null: the army's
   * colour only). Ancients' drawing (CCA BoardCanvas.paintLeaderBadge), unchanged.
   */
  public static void standard(Graphics2D g0, BufferedImage face, Color army, double x, double y, double dia) { standard(g0, face, army, x, y, dia, dia * STAFF); }

  /** The staff's usual length below the medal, for a medal of 1. */
  public static final double STAFF = 0.8;
  /** Clear air between the medal and the tops of the blocks it stands behind, for a medal of 1. */
  public static final double ABOVE = 0.08;

  /**
   * Where a standard stands (Mark, 30 Dec 2026, on Medieval 0.0.115: "needs to be in the background poking up above
   * blocks (if there's too many to stand besides) icon fully above, name to the side"): its foot on the ground at
   * (footX, footY) in the drawing. blocksTop: the highest drawn top of the blocks in front of it, or NaN when it stands
   * beside them with nothing in front. Behind blocks, the staff grows so the whole medal is above their tops.
   * Returns {medal centre x, medal centre y, staff length below the medal}.
   */
  public static double[] stand(double footX, double footY, double dia, double blocksTop) {
    double r = dia / 2, y = footY - dia * STAFF - r;
    if (!Double.isNaN(blocksTop)) y = Math.min(y, blocksTop - dia * ABOVE - r);
    return new double[] { footX, y, footY - y - r };
  }

  /** The Leader's name to the side of his medal: left-aligned just right of it, centred on its height, with a light
   *  halo so it reads on any ground or block. */
  public static void name(Graphics2D g0, String text, java.awt.Font font, Color ink, double x, double y, double dia) {
    if (text == null || text.isEmpty()) return;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setFont(font); java.awt.FontMetrics fm = g.getFontMetrics();
    float tx = (float) (x + dia / 2 + Math.max(3, dia * 0.1)), ty = (float) (y + (fm.getAscent() - fm.getDescent()) / 2.0);
    g.setColor(new Color(255, 250, 235, 200));
    for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g.drawString(text, tx + dx, ty + dy);
    g.setColor(ink); g.drawString(text, tx, ty);
    g.dispose();
  }

  /** As {@link #standard(Graphics2D, BufferedImage, Color, double, double, double)}, the staff staffLen long below
   *  the medal (from {@link #stand}). */
  public static void standard(Graphics2D g0, BufferedImage face, Color army, double x, double y, double dia, double staffLen) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    double r = dia / 2, ring = Math.max(2.5, dia * 0.09), rim = Math.max(1.5, dia * 0.045);
    double staff = staffLen, sw = Math.max(1.6, dia * 0.07), bar = dia * 0.62, by = y + r + dia * 0.12;
    Color gilt = new Color(214, 172, 62);
    g.setColor(new Color(0, 0, 0, 70)); g.fill(new Rectangle2D.Double(x - sw / 2 + 2, y + 3, sw, r + staff));             // the staff's shadow
    g.setColor(new Color(92, 62, 28)); g.fill(new Rectangle2D.Double(x - sw / 2, y, sw, r + staff));                         // the staff
    g.setColor(new Color(60, 38, 14)); g.fill(new Ellipse2D.Double(x - sw * 0.9, y + r + staff - sw * 0.6, sw * 1.8, sw * 1.2));   // its butt
    for (int k = -1; k <= 1; k += 2) {   // two ribbons, swallow-tailed
      double rx = x + k * bar * 0.27, rw = bar * 0.30, rh = dia * 0.55;
      Path2D rb = new Path2D.Double(); rb.moveTo(rx - rw / 2, by); rb.lineTo(rx + rw / 2, by); rb.lineTo(rx + rw / 2, by + rh); rb.lineTo(rx, by + rh * 0.8); rb.lineTo(rx - rw / 2, by + rh); rb.closePath();
      g.setColor(army.darker()); g.fill(rb); g.setColor(gilt); g.setStroke(new BasicStroke(1f)); g.draw(rb);
    }
    g.setColor(gilt); g.fill(new RoundRectangle2D.Double(x - bar / 2, by - sw * 0.7, bar, sw * 1.4, sw, sw));   // the gilt crossbar
    g.setColor(new Color(0, 0, 0, 80)); g.fill(new Ellipse2D.Double(x - r + 2.5, y - r + 3.5, dia, dia));          // the medal's shadow
    g.setColor(army); g.fill(new Ellipse2D.Double(x - r, y - r, dia, dia));                                          // the army's ring
    g.setColor(gilt); g.fill(new Ellipse2D.Double(x - r + ring, y - r + ring, dia - 2 * ring, dia - 2 * ring));      // gold rim
    double fr = r - ring - rim;
    if (face != null) g.drawImage(face, (int) Math.round(x - fr), (int) Math.round(y - fr), (int) Math.round(2 * fr), (int) Math.round(2 * fr), null);
    else { g.setColor(army.brighter()); g.fill(new Ellipse2D.Double(x - fr, y - fr, 2 * fr, 2 * fr)); }
    g.setStroke(new BasicStroke(1.2f)); g.setColor(new Color(60, 40, 10, 200)); g.draw(new Ellipse2D.Double(x - r, y - r, dia, dia));
    g.setColor(new Color(255, 240, 190, 110)); g.setStroke(new BasicStroke((float) Math.max(1, rim * 0.6)));
    g.draw(new Arc2D.Double(x - r + ring * 0.5, y - r + ring * 0.5, dia - ring, dia - ring, 95, 80, Arc2D.OPEN));     // a glint
    g.dispose();
  }

  /** The whole standard's box for a medal centred on (x, y), dia across: {left, top, width, height} (for clicks and
   *  hover). */
  public static double[] bounds(double x, double y, double dia) {
    double bar = dia * 0.62, h = dia / 2 + dia * 0.8 + dia * 0.6 * 0.07 + 3;
    return new double[] { x - Math.max(dia, bar) / 2, y - dia / 2, Math.max(dia, bar) + 2, dia / 2 + h };
  }

  /**
   * A crown or rank marker laid flat on the board below the standard (Mark, 30 Dec 2026, on Medieval 0.0.115's King
   * Henry: "on the board, laid down below the standard"): {@link #CROWN} of the medal across, centred on (footX, footY):
   * the staff's foot when it stands beside the unit, else the nearest open ground in view below the standard (the game
   * knows its clear spots), drawn before the blocks. squash is the board's foreshortening there: 1 flat, sin of the
   * camera's elevation tilted (TiltView.elevation()), so it lies on the ground in perspective.
   */
  public static void crownOnGround(Graphics2D g0, BufferedImage crown, double footX, double footY, double dia, double squash) {
    if (crown == null) return;
    double s = dia * CROWN, h = s * crown.getHeight() / Math.max(1, crown.getWidth()) * Math.max(0.05, Math.min(1, squash));
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setColor(new Color(0, 0, 0, 60)); g.fill(new Ellipse2D.Double(footX - s / 2 + 1.5, footY - h / 2 + 1.5, s, h));   // its shadow on the ground
    StandingBlocks.drawArt(g, crown, footX - s / 2, footY - h / 2, s, h);
    g.dispose();
  }

  /** A crown or rank marker {@link #CROWN} of the medal, centred above it, just overlapping its top (upright; on the
   *  battlefield it lies on the ground instead, {@link #crownOnGround}). */
  public static void crown(Graphics2D g, BufferedImage crown, double x, double y, double dia) {
    if (crown == null) return;
    double s = dia * CROWN, h = s * crown.getHeight() / Math.max(1, crown.getWidth());
    StandingBlocks.drawArt(g, crown, x - s / 2, y - dia / 2 - h * 0.85, s, h);
  }
}
