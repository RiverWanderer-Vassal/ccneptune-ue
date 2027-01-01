package ccue.ui;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * How pieces may be shown (core standard "Piece display options"; Mark, 29 Dec 2026, on Medieval: "We seem to be missing
 * the rich array of piece display options offered by CCN"). Each game offers, as its art allows, the same choices with
 * the same words: <b>Pieces</b> one of {@link Style} (Blocks, Figures, Labels as in the classic v4 module, Counters as
 * in the classic v5 module), with <b>Figure bases</b> under Figures; <b>Strength numbers</b>; <b>Leader names</b>;
 * <b>Hover over pieces</b> one of {@link Hover} (full, summary, none); in 3D <b>labels on the blocks</b>; on the edge
 * banners <b>their strength</b>. And the painters those styles share, from CCN UE ({@code BoardCanvas}): the classic
 * counter's frame, mnemonic tag and strength disc, the classic block with depth, its strength icons and name label.
 * Core v0.130.0.
 */
public final class PieceLook {
  private PieceLook() {}

  /** The Pieces choice (one at a time). A game offers those its art supports; the words are each game's ui.pieces.* keys. */
  public enum Style { BLOCKS, FIGURES, LABELS, COUNTERS }
  /** Hover over pieces: the enlarged piece and details, a summary (nationality, unit type, strength), or nothing. */
  public enum Hover { FULL, SUMMARY, NONE }

  /**
   * The classic (v4) counter, without its mnemonic and strength: a little shadow, a frame in the army's colour (frame),
   * a band across the top (band high) for the tag, a thin edge (side) round the picture, the picture filling its window,
   * cropped evenly. Draw the game's markers next, then {@link #labelTag} and {@link #labelStrength}.
   */
  /** How the game draws its art (its own scaling and caches). */
  public interface ArtDrawer { void draw(Graphics2D g, BufferedImage im, double x, double y, double w, double h); }
  /** Plain drawing, for a game without its own. */
  public static final ArtDrawer PLAIN = (g, im, x, y, w, h) -> g.drawImage(im, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), null);

  public static void labelCounter(Graphics2D g, BufferedImage im, Color frame, double x, double y, double w, double h, double side, double band, ArtDrawer art) {
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new Rectangle2D.Double(x + 3, y + 3, w, h));   // lying on the table: a little shadow
    labelFace(g, im, frame, x, y, w, h, side, band, art);
  }
  /**
   * The Labels view's counter as the approved labels sheet draws it (standards "Labels layout"; Mark, 1 Jan 2027, 21:48,
   * for all five games; 19:42: the bevel must show): {@link #labelCounter}'s frame and picture, face-on, with core
   * {@link Bevel}'s bevel in place of the drop shadow. Drawn at the screen's resolution and kept (the last 256 faces).
   */
  public static void labelCounterBevelled(Graphics2D g, BufferedImage im, Color frame, double x, double y, double w, double h, double side, double band, ArtDrawer art) {
    double s = Math.sqrt(Math.abs(g.getTransform().getDeterminant())); if (!(s > 0)) s = 1;
    int pw = (int) Math.max(1, Math.round(w * s)), ph = (int) Math.max(1, Math.round(h * s));
    FaceKey k = new FaceKey(im, frame.getRGB(), pw, ph, Math.round(side * s * 100), Math.round(band * s * 100));
    BufferedImage face;
    synchronized (FACES) { face = FACES.get(k); }
    if (face == null) {
      BufferedImage f = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB); Graphics2D fg = f.createGraphics();
      fg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      fg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      fg.scale(pw / w, ph / h); labelFace(fg, im, frame, 0, 0, w, h, side, band, art); fg.dispose();
      face = Bevel.make(f);
      synchronized (FACES) { FACES.put(k, face); }
    }
    g.drawImage(face, new java.awt.geom.AffineTransform(w / pw, 0, 0, h / ph, x, y), null);
  }
  private static final class FaceKey {
    final BufferedImage im; final int rgb, pw, ph; final long side, band;
    FaceKey(BufferedImage im, int rgb, int pw, int ph, long side, long band) { this.im = im; this.rgb = rgb; this.pw = pw; this.ph = ph; this.side = side; this.band = band; }
    @Override public boolean equals(Object o) { if (!(o instanceof FaceKey)) return false; FaceKey k = (FaceKey) o; return k.im == im && k.rgb == rgb && k.pw == pw && k.ph == ph && k.side == side && k.band == band; }
    @Override public int hashCode() { return ((System.identityHashCode(im) * 31 + rgb) * 31 + pw) * 31 + ph + (int) (side * 7 + band * 13); }
  }
  private static final java.util.Map<FaceKey, BufferedImage> FACES = new java.util.LinkedHashMap<FaceKey, BufferedImage>(64, 0.75f, true) {
    @Override protected boolean removeEldestEntry(java.util.Map.Entry<FaceKey, BufferedImage> e) { return size() > 256; }
  };
  private static void labelFace(Graphics2D g, BufferedImage im, Color frame, double x, double y, double w, double h, double side, double band, ArtDrawer art) {
    g.setColor(frame); g.fill(new Rectangle2D.Double(x, y, w, h));
    if (im == null) return;
    double picW = w - 2 * side, picH = h - band - side;
    double k = Math.max(picW / im.getWidth(), picH / im.getHeight()), iw = im.getWidth() * k, ih = im.getHeight() * k;
    Shape clip0 = g.getClip(); g.clip(new Rectangle2D.Double(x + side, y + band, picW, picH));
    (art == null ? PLAIN : art).draw(g, im, x + side + (picW - iw) / 2, y + band + (picH - ih) / 2, iw, ih);
    g.setClip(clip0);
  }
  /** The mnemonic tag in the counter's top band (black capitals on white, as v4's unit_*.png), centred on cx. */
  public static void labelTag(Graphics2D g, String t, double cx, double y, double band) {
    if (t == null) return;
    g.setFont(new Font("Serif", Font.BOLD, (int) Math.round(band * 1.05))); FontMetrics fm = g.getFontMetrics();
    double tw = fm.stringWidth(t) + band * 0.3, th = band * 1.02;
    double tx = cx - tw / 2, ty = y + (band - th) / 2;
    g.setColor(Color.WHITE); g.fill(new Rectangle2D.Double(tx, ty, tw, th));
    g.setColor(Color.BLACK); g.drawString(t, (float) (cx - fm.stringWidth(t) / 2.0), (float) (ty + th / 2 + fm.getAscent() * 0.36));
  }
  /** The classic counter's strength: a white disc with a black ring and number, centred at (cx, cy), radius r. */
  public static void labelStrength(Graphics2D g, int n, double cx, double cy, double r) {
    g.setColor(new Color(0, 0, 0, 80)); g.fill(new Ellipse2D.Double(cx - r + 1, cy - r + 1, 2 * r, 2 * r));
    g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) Math.max(1, r * 0.1))); g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setFont(new Font("Serif", Font.BOLD, (int) Math.round(r * 1.75)));
    FontMetrics fm = g.getFontMetrics(); String sn = String.valueOf(n);
    g.drawString(sn, (float) (cx - fm.stringWidth(sn) / 2.0), (float) (cy + fm.getAscent() * 0.36));
  }

  /** The classic (v5) block: the front face at (x, y), w wide and h high, with its top and right side dep deep (shaded). */
  public static void classicBlock(Graphics2D g, Color c, double x, double y, double w, double h, double dep) {
    // its shadow on the table: the whole block's outline, the right-hand side face too (Mark, 20 Nov 2026: "the under
    // block shadowing doesn't do justice to the right hand edge")
    double so = Math.max(2, w * 0.04);
    java.awt.geom.Path2D sh = new java.awt.geom.Path2D.Double();
    sh.moveTo(x + so, y + so); sh.lineTo(x + dep + so, y - dep + so); sh.lineTo(x + w + dep + so, y - dep + so);
    sh.lineTo(x + w + dep + so, y + h - dep + so); sh.lineTo(x + w + so, y + h + so); sh.lineTo(x + so, y + h + so); sh.closePath();
    g.setColor(new Color(0, 0, 0, 90)); g.fill(sh);
    java.awt.geom.Path2D top = new java.awt.geom.Path2D.Double();
    top.moveTo(x, y); top.lineTo(x + dep, y - dep); top.lineTo(x + w + dep, y - dep); top.lineTo(x + w, y); top.closePath();
    java.awt.geom.Path2D side = new java.awt.geom.Path2D.Double();
    side.moveTo(x + w, y); side.lineTo(x + w + dep, y - dep); side.lineTo(x + w + dep, y + h - dep); side.lineTo(x + w, y + h); side.closePath();
    g.setColor(shade(c, 1.18)); g.fill(top);
    g.setColor(shade(c, 0.72)); g.fill(side);
    g.setColor(c); g.fill(new Rectangle2D.Double(x, y, w, h));
    g.setColor(shade(c, 0.5)); g.setStroke(new BasicStroke(0.8f)); g.draw(top); g.draw(side); g.draw(new Rectangle2D.Double(x, y, w, h));
  }
  /** c lighter (f > 1) or darker (f < 1); white stays visible as a light grey when darkened. */
  public static Color shade(Color c, double f) {
    if (f > 1) return new Color((int) Math.min(255, c.getRed() + (255 - c.getRed()) * (f - 1)), (int) Math.min(255, c.getGreen() + (255 - c.getGreen()) * (f - 1)), (int) Math.min(255, c.getBlue() + (255 - c.getBlue()) * (f - 1)));
    return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f));
  }
  /** The classic (v5) strength icons (CCN v5 Reference Manual 4.9, "Show unit blocks as: icons", its default): one small black block for each,
   *  in a column down the block's right edge, from the top. */
  public static void strengthIcons(Graphics2D g, int n, double rightX, double topY, double faceH, double stdH, double dep) {
    // centred on the block's right-hand side face, across it and along it (Mark, 20 Nov 2026: "centre on the right hand edge
    // (vertically and horizontally). 4 blocks is a standard size that you can use for 3 and 2 blocks. 5 and 6 block
    // indicators will be re-scaled to fit"): white-edged black blocks from the top down, the cavalry block's 4-block
    // strip the standard (stdH), 1 to 4 at that size, 5 and more closer and smaller within the same length
    if (n <= 0) return;
    double slot4 = stdH * 0.21, len = slot4 * (3 + 0.74);
    double slot = n <= 4 ? slot4 : len / (n - 1 + 0.74), bh = slot * 0.74;
    double total = slot * (n - 1) + bh, y0 = topY + faceH / 2 - total / 2;
    double a = dep * 0.14, b = dep * 0.86;   // on the side face, slanted with it, its middle at the face's middle
    for (int i = 0; i < n; i++) {
      double yy = y0 + i * slot;
      java.awt.geom.Path2D q = new java.awt.geom.Path2D.Double();
      q.moveTo(rightX + a, yy - a); q.lineTo(rightX + b, yy - b); q.lineTo(rightX + b, yy - b + bh); q.lineTo(rightX + a, yy - a + bh); q.closePath();
      g.setColor(new Color(15, 15, 15)); g.fill(q);
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) Math.max(0.8, dep * 0.1))); g.draw(q);
    }
  }
  /** v5's Leader name: white italics on a blue label, centred under the block (Rolica, v5.1). */
  public static void classicName(Graphics2D g, String nm, double cx, double top, double size) {
    g.setFont(new Font("SansSerif", Font.ITALIC, (int) Math.round(size)));
    FontMetrics fm = g.getFontMetrics(); double w = fm.stringWidth(nm) + size * 0.6, h = fm.getAscent() + fm.getDescent() * 0.6;
    g.setColor(new Color(58, 120, 205, 225)); g.fill(new java.awt.geom.RoundRectangle2D.Double(cx - w / 2, top, w, h, 5, 5));
    g.setColor(Color.WHITE); g.drawString(nm, (float) (cx - fm.stringWidth(nm) / 2.0), (float) (top + fm.getAscent() * 0.98));
  }
  /**
   * A single block's strength on its face (core standard "Strength on a single block"; Mark, 29 Dec 2026, on Medieval
   * 0.0.70: "your strength count on the single block is excellent"; from CCM UE): the game's own numeral art (CCM: the
   * classic 2.2.0 module's hits-N pictures) centred at (cx, cy), at the block art's scale; without it, a dark disc with
   * the white number centred at (discX, discY). The other choice is {@link #strengthIcons} up the block's side.
   */
  public static void faceNumber(Graphics2D g, BufferedImage numeral, int n, double cx, double cy, double scale, double discX, double discY) {
    if (numeral != null) {
      double w = numeral.getWidth() * scale, h = numeral.getHeight() * scale;
      g.drawImage(numeral, (int) (cx - w / 2), (int) (cy - h / 2), (int) w, (int) h, null);
      return;
    }
    g.setFont(new Font("SansSerif", Font.BOLD, 12));
    g.setColor(new Color(0, 0, 0, 175)); g.fill(new Ellipse2D.Double(discX - 9, discY - 9, 18, 18));
    g.setColor(Color.WHITE); String t = String.valueOf(n); FontMetrics fm = g.getFontMetrics();
    g.drawString(t, (float) (discX - fm.stringWidth(t) / 2.0), (float) (discY + 4));
  }
  /** The strength as v4 and v5 show it: a white disc with a black ring and number, centred near (cx, cy). */
  public static void strengthDisc(Graphics2D g, int n, double cornerX, double cornerY, double r) {
    double cx = cornerX - r * 0.45, cy = cornerY - r * 0.35;
    Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(0, 0, 0, 80)); g.fill(new Ellipse2D.Double(cx - r + 1.5, cy - r + 1.5, 2 * r, 2 * r));
    g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) Math.max(1.2, r * 0.12))); g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setFont(new Font("Serif", Font.BOLD, (int) Math.round(r * 1.55)));
    FontMetrics fm = g.getFontMetrics(); String sn = String.valueOf(n);
    g.drawString(sn, (float) (cx - fm.stringWidth(sn) / 2.0), (float) (cy + fm.getAscent() * 0.36));
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
  }
}
