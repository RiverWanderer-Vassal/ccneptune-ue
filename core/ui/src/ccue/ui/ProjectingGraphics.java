package ccue.ui;

import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.TextLayout;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.Map;

/**
 * A Graphics2D for the tilted board ({@link TiltView}): the code that draws in board units draws through it unchanged,
 * and every shape, picture and piece of text lands where it belongs on the tilted board.
 * <ul>
 * <li>{@link Mode#PLANE}: lying on the board. A shape's points go through the projection (lines stay lines, curves are
 *     flattened first); a stroke is outlined in board units first, so lines narrow with distance as on a table; a picture
 *     is drawn in tiles, each by the affine transform that fits its corners; text is filled from its outline.</li>
 * <li>{@link Mode#UPRIGHT}: standing up, facing the player (dice, the combat window, cards held up, animations): each
 *     call is drawn by the ordinary transform that places and sizes the board at the centre of what it draws, or, once
 *     {@link #anchored} at a point, at that point, so a thing drawn in several calls (a card, its strip and its frame)
 *     stands as one.</li>
 * </ul>
 * The underlying Graphics2D is in tilt units; its transform is never changed except around an upright call.
 */
public final class ProjectingGraphics extends Graphics2D {
  public enum Mode { PLANE, UPRIGHT }
  private final Graphics2D g;
  private final TiltView tv;
  private final Mode mode;
  /** The caller's own transform (board units). */
  private AffineTransform u = new AffineTransform();
  private Stroke stroke;
  private Shape userClip;
  private final Shape baseClip;
  private final AffineTransform base;
  /** Upright only: the board point every call stands at (board units), or null for each call's own centre. */
  private Point2D anchor;

  public ProjectingGraphics(Graphics2D g, TiltView tv, Mode mode) {
    this.g = g; this.tv = tv; this.mode = mode; this.stroke = g.getStroke(); this.baseClip = g.getClip(); this.base = g.getTransform();
  }
  private ProjectingGraphics(ProjectingGraphics o) {
    this(( Graphics2D) o.g.create(), o.tv, o.mode);
    u = new AffineTransform(o.u); stroke = o.stroke; userClip = o.userClip; anchor = o.anchor;
  }
  public Mode mode() { return mode; }
  /** The same drawing, the other way up (upright inside a plane drawing, or the reverse). */
  public ProjectingGraphics as(Mode m) { ProjectingGraphics p = new ProjectingGraphics((Graphics2D) g.create(), tv, m); p.u = new AffineTransform(u); p.stroke = stroke; return p; }
  /** A copy whose upright calls all stand at {@code a} (the caller's units): the parts of one thing, drawn in several
   *  calls, keep together. Each call alone stands at its own centre, sized as the board is there, so a strip along a
   *  card's foot came out bigger and lower than the card above it (a grey line across the played cards, CCA 0.1.197). */
  public ProjectingGraphics anchored(Point2D a) { ProjectingGraphics p = new ProjectingGraphics(this); p.anchor = u.transform(a, null); return p; }
  private Point2D stand(Point2D c) { return anchor != null ? anchor : c; }

  // ------------------------------------------------------------------ geometry

  /** A shape in board units, into tilt units. */
  public Shape project(Shape s) {
    if (mode == Mode.UPRIGHT) {
      Rectangle2D b = s.getBounds2D();
      return tv.upright(stand(new Point2D.Double(b.getCenterX(), b.getCenterY()))).createTransformedShape(s);
    }
    Path2D.Double p = new Path2D.Double();
    double[] c = new double[6]; double[] m = tv.matrix();
    for (PathIterator it = s.getPathIterator(null, 0.4); !it.isDone(); it.next()) {
      int t = it.currentSegment(c);
      if (t == PathIterator.SEG_CLOSE) { p.closePath(); continue; }
      double[] q = TiltView.apply(m, c[0], c[1]);
      if (t == PathIterator.SEG_MOVETO) p.moveTo(q[0], q[1]); else p.lineTo(q[0], q[1]);
    }
    return p;
  }
  private Shape toBoard(Shape s) { return u.isIdentity() ? s : u.createTransformedShape(s); }

  @Override public void fill(Shape s) { g.fill(project(toBoard(s))); }
  @Override public void draw(Shape s) {
    Stroke st = stroke != null ? stroke : new BasicStroke(1f);
    if (mode == Mode.UPRIGHT) {   // the stroke drawn as it is, round the upright shape
      Rectangle2D b = toBoard(s).getBounds2D();
      at(new Point2D.Double(b.getCenterX(), b.getCenterY()), gg -> { gg.setStroke(st); gg.draw(s); });
      return;
    }
    fill(st.createStrokedShape(s));
  }
  /** Runs {@code r} on the underlying graphics set to draw the caller's units upright at board point {@code a}. */
  private void at(Point2D a, java.util.function.Consumer<Graphics2D> r) {
    Graphics2D gg = (Graphics2D) g.create();
    try {
      AffineTransform t = new AffineTransform(base); t.concatenate(tv.upright(stand(a))); t.concatenate(u);
      gg.setTransform(t); r.accept(gg);
    } finally { gg.dispose(); }
  }

  // ------------------------------------------------------------------ pictures

  @Override public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) {
    BufferedImage im = buffered(img); if (im == null) return true;
    AffineTransform m = new AffineTransform(u); if (xform != null) m.concatenate(xform);
    int w = im.getWidth(), h = im.getHeight();
    if (mode == Mode.UPRIGHT) {
      Point2D c = m.transform(new Point2D.Double(w / 2.0, h / 2.0), null);
      Graphics2D gg = (Graphics2D) g.create();
      try { AffineTransform t = new AffineTransform(base); t.concatenate(tv.upright(stand(c))); t.concatenate(m); gg.setTransform(t); gg.drawImage(im, 0, 0, null); } finally { gg.dispose(); }
      return true;
    }
    // lying flat: a clear border of PAD pixels round the picture, so its slanted edges fall inside the smoothing and
    // come out soft (Java draws a picture's own edge under a shear with hard steps; Mark's bevelled markers, 2 Jan 2027)
    im = padded(im); m.translate(-PAD, -PAD); w = im.getWidth(); h = im.getHeight();
    Graphics2D g = (Graphics2D) this.g.create();
    if (g.getRenderingHint(RenderingHints.KEY_INTERPOLATION) == null || g.getRenderingHint(RenderingHints.KEY_INTERPOLATION) == RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    try {
    // tiles small enough that an affine transform is true to the projection within a fraction of a pixel
    Point2D a = m.transform(new Point2D.Double(0, 0), null), b = m.transform(new Point2D.Double(w, h), null);
    double size = Math.max(Math.abs(b.getX() - a.getX()), Math.abs(b.getY() - a.getY()));
    int n = (int) Math.max(1, Math.min(16, Math.ceil(size / (tv.piece() * 0.75))));
    double[] hm = tv.matrix();
    for (int ty = 0; ty < n; ty++) for (int tx = 0; tx < n; tx++) {
      int x0 = tx * w / n, x1 = (tx + 1) * w / n, y0 = ty * h / n, y1 = (ty + 1) * h / n;
      if (x1 <= x0 || y1 <= y0) continue;
      Point2D p0 = m.transform(new Point2D.Double(x0, y0), null), p1 = m.transform(new Point2D.Double(x1, y0), null), p2 = m.transform(new Point2D.Double(x0, y1), null);
      double[] q0 = TiltView.apply(hm, p0.getX(), p0.getY()), q1 = TiltView.apply(hm, p1.getX(), p1.getY()), q2 = TiltView.apply(hm, p2.getX(), p2.getY());
      double sw = x1 - x0, sh = y1 - y0;
      AffineTransform t = new AffineTransform((q1[0] - q0[0]) / sw, (q1[1] - q0[1]) / sw, (q2[0] - q0[0]) / sh, (q2[1] - q0[1]) / sh, q0[0], q0[1]);
      // a hair's overlap, so the seams between tiles never show the board through
      t.scale(1 + 0.6 / sw, 1 + 0.6 / sh);
      g.drawImage(n == 1 ? im : im.getSubimage(x0, y0, x1 - x0, y1 - y0), t, null);
    }
    } finally { g.dispose(); }
    return true;
  }
  /** The clear border a picture lying flat gets (pixels). */
  static final int PAD = 2;
  private static final Map<BufferedImage, BufferedImage> PADDED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
  static BufferedImage padded(BufferedImage im) {
    return PADDED.computeIfAbsent(im, a -> { BufferedImage b = new BufferedImage(a.getWidth() + 2 * PAD, a.getHeight() + 2 * PAD, BufferedImage.TYPE_INT_ARGB_PRE);
      Graphics2D bg = b.createGraphics(); bg.drawImage(a, PAD, PAD, null); bg.dispose(); return b; });
  }
  private static final Map<Image, BufferedImage> CONVERTED = new java.util.WeakHashMap<>();
  private static BufferedImage buffered(Image img) {
    if (img == null) return null;
    if (img instanceof BufferedImage) return (BufferedImage) img;
    BufferedImage b = CONVERTED.get(img);
    if (b != null) return b;
    int w = img.getWidth(null), h = img.getHeight(null);
    if (w <= 0 || h <= 0) return null;
    b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
    Graphics2D bg = b.createGraphics(); bg.drawImage(img, 0, 0, null); bg.dispose();
    CONVERTED.put(img, b); return b;
  }
  private boolean place(Image img, double x, double y, double w, double h) {
    BufferedImage im = buffered(img); if (im == null || w == 0 || h == 0) return true;
    AffineTransform t = AffineTransform.getTranslateInstance(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
    return drawImage(im, t, null);
  }
  @Override public boolean drawImage(Image img, int x, int y, ImageObserver o) { BufferedImage b = buffered(img); return b == null || place(b, x, y, b.getWidth(), b.getHeight()); }
  @Override public boolean drawImage(Image img, int x, int y, int w, int h, ImageObserver o) { return place(img, x, y, w, h); }
  @Override public boolean drawImage(Image img, int x, int y, Color bg, ImageObserver o) { return drawImage(img, x, y, o); }
  @Override public boolean drawImage(Image img, int x, int y, int w, int h, Color bg, ImageObserver o) { return place(img, x, y, w, h); }
  @Override public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, ImageObserver o) {
    BufferedImage b = buffered(img); if (b == null) return true;
    int x0 = Math.max(0, Math.min(sx1, sx2)), y0 = Math.max(0, Math.min(sy1, sy2)), x1 = Math.min(b.getWidth(), Math.max(sx1, sx2)), y1 = Math.min(b.getHeight(), Math.max(sy1, sy2));
    if (x1 <= x0 || y1 <= y0) return true;
    return place(b.getSubimage(x0, y0, x1 - x0, y1 - y0), Math.min(dx1, dx2), Math.min(dy1, dy2), Math.abs(dx2 - dx1), Math.abs(dy2 - dy1));
  }
  @Override public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, Color bg, ImageObserver o) { return drawImage(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, o); }
  @Override public void drawImage(BufferedImage img, BufferedImageOp op, int x, int y) { drawImage(op == null ? img : op.filter(img, null), x, y, null); }
  @Override public void drawRenderedImage(RenderedImage img, AffineTransform xform) { if (img instanceof BufferedImage) drawImage((BufferedImage) img, xform, null); }
  @Override public void drawRenderableImage(RenderableImage img, AffineTransform xform) { drawRenderedImage(img.createDefaultRendering(), xform); }

  // ------------------------------------------------------------------ text

  @Override public void drawString(String s, float x, float y) {
    if (s == null || s.isEmpty()) return;
    // text always faces the player, in either mode: crisp, hinted and quick, placed and sized as the board is where it
    // stands (lying flat, the far names were hard to read, and filling each glyph's projected outline cost a frame 8 ms
    // on a Grand Battle map)
    Rectangle2D b = getFontMetrics().getStringBounds(s, this);
    Point2D c = u.transform(new Point2D.Double(x + b.getCenterX(), y + b.getCenterY()), null);
    Font f = getFont();
    at(c, gg -> { gg.setFont(f); gg.setPaint(g.getPaint()); gg.drawString(s, x, y); });
  }
  @Override public void drawString(String s, int x, int y) { drawString(s, (float) x, (float) y); }
  @Override public void drawString(AttributedCharacterIterator it, int x, int y) { drawString(it, (float) x, (float) y); }
  @Override public void drawString(AttributedCharacterIterator it, float x, float y) {
    TextLayout tl = new TextLayout(it, getFontRenderContext());
    fill(tl.getOutline(AffineTransform.getTranslateInstance(x, y)));
  }
  @Override public void drawGlyphVector(GlyphVector gv, float x, float y) { fill(gv.getOutline(x, y)); }

  // ------------------------------------------------------------------ the simple shapes

  @Override public void drawLine(int x1, int y1, int x2, int y2) { draw(new Line2D.Double(x1, y1, x2, y2)); }
  @Override public void fillRect(int x, int y, int w, int h) { fill(new Rectangle2D.Double(x, y, w, h)); }
  @Override public void drawRect(int x, int y, int w, int h) { draw(new Rectangle2D.Double(x, y, w, h)); }
  @Override public void clearRect(int x, int y, int w, int h) { Paint p = g.getPaint(); g.setPaint(getBackground()); fillRect(x, y, w, h); g.setPaint(p); }
  @Override public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) { draw(new RoundRectangle2D.Double(x, y, w, h, aw, ah)); }
  @Override public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) { fill(new RoundRectangle2D.Double(x, y, w, h, aw, ah)); }
  @Override public void drawOval(int x, int y, int w, int h) { draw(new Ellipse2D.Double(x, y, w, h)); }
  @Override public void fillOval(int x, int y, int w, int h) { fill(new Ellipse2D.Double(x, y, w, h)); }
  @Override public void drawArc(int x, int y, int w, int h, int s, int a) { draw(new Arc2D.Double(x, y, w, h, s, a, Arc2D.OPEN)); }
  @Override public void fillArc(int x, int y, int w, int h, int s, int a) { fill(new Arc2D.Double(x, y, w, h, s, a, Arc2D.PIE)); }
  @Override public void drawPolyline(int[] xs, int[] ys, int n) { if (n < 2) return; Path2D p = new Path2D.Double(); p.moveTo(xs[0], ys[0]); for (int i = 1; i < n; i++) p.lineTo(xs[i], ys[i]); draw(p); }
  @Override public void drawPolygon(int[] xs, int[] ys, int n) { draw(new Polygon(xs, ys, n)); }
  @Override public void fillPolygon(int[] xs, int[] ys, int n) { fill(new Polygon(xs, ys, n)); }
  @Override public void copyArea(int x, int y, int w, int h, int dx, int dy) { }

  // ------------------------------------------------------------------ state: the caller's transform, clip and stroke

  @Override public void translate(int x, int y) { u.translate(x, y); }
  @Override public void translate(double x, double y) { u.translate(x, y); }
  @Override public void rotate(double t) { u.rotate(t); }
  @Override public void rotate(double t, double x, double y) { u.rotate(t, x, y); }
  @Override public void scale(double sx, double sy) { u.scale(sx, sy); }
  @Override public void shear(double sx, double sy) { u.shear(sx, sy); }
  @Override public void transform(AffineTransform t) { u.concatenate(t); }
  @Override public void setTransform(AffineTransform t) { u = new AffineTransform(t); }
  @Override public AffineTransform getTransform() { return new AffineTransform(u); }
  @Override public void setStroke(Stroke s) { stroke = s; }
  @Override public Stroke getStroke() { return stroke; }
  @Override public void clip(Shape s) {
    if (s == null) return;
    Shape b = toBoard(s);
    userClip = userClip == null ? b : intersect(userClip, b);
    g.clip(project(b));
  }
  private static Shape intersect(Shape a, Shape b) { Area r = new Area(a); r.intersect(new Area(b)); return r; }
  @Override public void setClip(Shape s) {
    g.setClip(baseClip); userClip = null;
    if (s != null) clip(s);
  }
  @Override public void setClip(int x, int y, int w, int h) { setClip(new Rectangle(x, y, w, h)); }
  @Override public void clipRect(int x, int y, int w, int h) { clip(new Rectangle(x, y, w, h)); }
  @Override public Shape getClip() {
    if (userClip == null) return null;
    try { return u.createInverse().createTransformedShape(userClip); } catch (NoninvertibleTransformException e) { return null; }
  }
  @Override public Rectangle getClipBounds() { Shape c = getClip(); return c == null ? null : c.getBounds(); }
  @Override public boolean hit(Rectangle r, Shape s, boolean onStroke) { return false; }

  // ------------------------------------------------------------------ handed through

  @Override public Graphics create() { return new ProjectingGraphics(this); }
  @Override public void dispose() { g.dispose(); }
  @Override public GraphicsConfiguration getDeviceConfiguration() { return g.getDeviceConfiguration(); }
  @Override public void setComposite(Composite c) { g.setComposite(c); }
  @Override public Composite getComposite() { return g.getComposite(); }
  @Override public void setPaint(Paint p) { g.setPaint(p); }
  @Override public Paint getPaint() { return g.getPaint(); }
  @Override public void setRenderingHint(RenderingHints.Key k, Object v) { g.setRenderingHint(k, v); }
  @Override public Object getRenderingHint(RenderingHints.Key k) { return g.getRenderingHint(k); }
  @Override public void setRenderingHints(Map<?, ?> h) { g.setRenderingHints(h); }
  @Override public void addRenderingHints(Map<?, ?> h) { g.addRenderingHints(h); }
  @Override public RenderingHints getRenderingHints() { return g.getRenderingHints(); }
  @Override public void setBackground(Color c) { g.setBackground(c); }
  @Override public Color getBackground() { return g.getBackground(); }
  @Override public FontRenderContext getFontRenderContext() { return g.getFontRenderContext(); }
  @Override public Color getColor() { return g.getColor(); }
  @Override public void setColor(Color c) { g.setColor(c); }
  @Override public void setPaintMode() { g.setPaintMode(); }
  @Override public void setXORMode(Color c) { g.setXORMode(c); }
  @Override public Font getFont() { return g.getFont(); }
  @Override public void setFont(Font f) { g.setFont(f); }
  @Override public FontMetrics getFontMetrics(Font f) { return g.getFontMetrics(f); }
}
