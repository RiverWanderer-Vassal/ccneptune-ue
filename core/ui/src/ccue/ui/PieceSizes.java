package ccue.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/**
 * One size per piece type for the <b>Labels</b> and <b>One block</b> views, the same in every game (core standard
 * "Labels and one block at shared sizes"; Mark, 30 Dec 2026: "label and single blocks are too big; show scaling options
 * that allow for a leader block and a marker block in the same hex"; "we will apply the same label and single block
 * scales across all games - per piece type (e.g. leader, foot, cavalry etc)"; "except CCSB has two leader types - foot
 * on a smaller leader block than mounted"; "go with medium"). The multi-block views keep each game's printed block
 * sizes ({@link TrueSize}). Sizes are the label's (the sticker's) in millimetres against the printed 54 mm hex; in the
 * One block view the block around the label is {@link #BLOCK_FACE} times larger. A Leader stands on a tall rectangular
 * block. The places put a unit, its Leader (in front, upper left) and a marker block (behind, upper right) in one hex.
 * Strength: Medieval's numeral (0.0.70: black, bold, white edge, lower right of the face), {@link #numeral}.
 */
public final class PieceSizes {
  private PieceSizes() {}

  /** A piece type and its label size (mm, width x height). */
  public enum Kind {
    FOOT(21, 21), MOUNTED(24, 24), LARGE(27, 27), WIDE(27, 21), LEADER(18, 22), FOOT_LEADER(14, 18), MARKER(13, 13);
    public final double wMm, hMm;
    Kind(double w, double h) { wMm = w; hMm = h; }
    /** The label's width in the One block view's block face (mm). */
    public double blockMm() { return wMm * BLOCK_FACE; }
  }
  /** The block face around a label in the One block view: the label is 86% of it, as GMT's stickers on their blocks. */
  public static final double BLOCK_FACE = 1 / 0.86;
  /** Napoleonics' army-colour border round a label (mm): its stickers have no coloured edge of their own (Mark, 30 Dec 2026). */
  public static final double BORDER_MM = 1.2;

  /** The scale that draws a face of facePx pixels at this type's size (board units per pixel). */
  public static double scale(Kind k, boolean block, double facePx, double unitsPerMm, double fallback) {
    return TrueSize.scale(block ? k.blockMm() : k.wMm, facePx, unitsPerMm, fallback);
  }

  /** Where a unit's label or block centre sits (board units from the hex centre): to the right and low when its hex also
   *  holds a Leader (unitMm = the unit's size in mm, Kind.wMm), else in the middle. */
  public static Point2D unitAt(double unitMm, boolean crowded, boolean block, double unitsPerMm) {
    if (!crowded) return new Point2D.Double(0, 0);
    double k = (block ? BLOCK_FACE : 1) * unitsPerMm;
    return new Point2D.Double(0.12 * unitMm * k, 0.28 * unitMm * k);
  }
  /** Where its Leader's tall block centre sits: in front, at the upper left. */
  public static Point2D leaderAt(double unitMm, boolean block, double unitsPerMm) {
    double k = (block ? BLOCK_FACE : 1) * unitsPerMm;
    return new Point2D.Double(-0.50 * unitMm * k, -0.10 * unitMm * k);
  }
  /** Where a marker block centre sits: behind, at the upper right, inside the hex. */
  public static Point2D markerAt(double unitMm, boolean block, double unitsPerMm) {
    double k = (block ? BLOCK_FACE : 1) * unitsPerMm;
    return new Point2D.Double((0.36 * unitMm + 0.22 * Kind.MARKER.wMm) * k, -0.42 * unitMm * k);
  }

  /** A Leader's square sticker on his tall block: the portrait fills the face, cropped at the sides; a framed sticker
   *  (its own coloured edge, as Ancients' and Medieval's) keeps its frame round the portrait. */
  public static BufferedImage tallFace(BufferedImage sticker, Kind k, boolean framed, Color fill) {
    int s = Math.min(sticker.getWidth(), sticker.getHeight());
    int w = Math.max(40, s * 2), h = (int) Math.round(w * k.hMm / k.wMm);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    int ox = (sticker.getWidth() - s) / 2, oy = (sticker.getHeight() - s) / 2, in = 0, fr = 0;
    Color edge = fill;
    if (framed) { edge = new Color(sticker.getRGB(ox + Math.max(1, s / 40), oy + s / 2), true); in = (int) Math.round(s * 0.11); fr = (int) Math.round(w * 0.09); }
    if (edge != null && edge.getAlpha() > 0) { g.setColor(new Color(edge.getRed(), edge.getGreen(), edge.getBlue())); g.fillRect(0, 0, w, h); }
    int iw = w - 2 * fr, ih = h - 2 * fr, ss = s - 2 * in;
    double sc = Math.max((double) iw / ss, (double) ih / ss);
    double cw = iw / sc, ch = ih / sc;   // the part of the portrait that shows: all its height, the middle of its width
    int sx = (int) Math.round(ox + in + (ss - cw) / 2), sy = oy + in;
    g.drawImage(sticker, fr, fr, fr + iw, fr + ih, sx, sy, (int) Math.round(sx + cw), (int) Math.round(sy + ch), null);
    g.dispose();
    return out;
  }

  /** Napoleonics' army-colour border round a label at (x, y, w, h), in board units. */
  public static void border(Graphics2D g, Color army, double x, double y, double w, double h, double unitsPerMm) {
    double b = BORDER_MM * unitsPerMm;
    Stroke old = g.getStroke(); Color oc = g.getColor();
    g.setColor(army); g.setStroke(new BasicStroke((float) b, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
    g.draw(new java.awt.geom.Rectangle2D.Double(x + b / 2, y + b / 2, w - b, h - b));
    g.setStroke(old); g.setColor(oc);
  }

  /** Medieval's strength numeral (0.0.70): black, bold, a white edge, centred on its place at the face's lower right
   *  ({@link #numeralAt}); faceH = the face's height in board units. */
  public static void numeral(Graphics2D g0, int n, double faceCx, double faceCy, double faceW, double faceH) {
    Point2D at = numeralAt(faceCx, faceCy, faceW, faceH);
    double h = faceH * 0.30;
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
  /** The numeral's centre: at the lower right of the face. */
  public static Point2D numeralAt(double faceCx, double faceCy, double faceW, double faceH) {
    return new Point2D.Double(faceCx + faceW * 0.31, faceCy + faceH * 0.30);
  }
}
