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
  public static void standard(Graphics2D g0, BufferedImage face, Color army, double x, double y, double dia) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    double r = dia / 2, ring = Math.max(2.5, dia * 0.09), rim = Math.max(1.5, dia * 0.045);
    double staff = dia * 0.8, sw = Math.max(1.6, dia * 0.07), bar = dia * 0.62, by = y + r + dia * 0.12;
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

  /** A crown or rank marker {@link #CROWN} of the medal, centred above it, just overlapping its top. */
  public static void crown(Graphics2D g, BufferedImage crown, double x, double y, double dia) {
    if (crown == null) return;
    double s = dia * CROWN, h = s * crown.getHeight() / Math.max(1, crown.getWidth());
    StandingBlocks.drawArt(g, crown, x - s / 2, y - dia / 2 - h * 0.85, s, h);
  }
}
