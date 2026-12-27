package ccue.ui;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.GrayFilter;
import javax.swing.ImageIcon;

/**
 * A picture shown smaller than its art that stays sharp on a scaled (HiDPI) screen (Mark, 23 Dec 2026: "Fix the rest of
 * the blurriness in core"; from CCN UE 0.1.504, after a tester's blurry Personality card). A plain
 * {@code new ImageIcon(im.getScaledInstance(w, h))} is scaled down to w x h first, then a 125%, 150% or 200% screen
 * scales that small copy up again: soft. This icon is the same w x h on the page and paints exactly as before at 100%;
 * on a scaled screen it draws a copy made once from the full art at the screen's own pixel size (never larger than the
 * art), so it costs no more to paint than the plain icon.
 */
public final class SharpIcon extends ImageIcon {
  private final BufferedImage full;
  private final int w, h;
  /** The copy at the screen's size, and the screen scale it was made for. */
  private BufferedImage dev; private double devScale;

  private SharpIcon(BufferedImage full, Image small, int w, int h) { super(small); this.full = full; this.w = w; this.h = h; }

  /** The art at w x h (smoothly scaled, as a plain icon would be), sharp on a scaled screen; null for no art. */
  public static ImageIcon of(BufferedImage im, int w, int h) {
    if (im == null) return null;
    w = Math.max(1, w); h = Math.max(1, h);
    return new SharpIcon(im, im.getScaledInstance(w, h, Image.SCALE_SMOOTH), w, h);
  }
  /** The same with the 100% copy already made ({@code small} is {@code im} at its size). */
  public static ImageIcon of(BufferedImage im, BufferedImage small) {
    if (small == null) return null;
    if (im == null) return new ImageIcon(small);
    return new SharpIcon(im, small, small.getWidth(), small.getHeight());
  }
  /** The art at h pixels high, its width in proportion. */
  public static ImageIcon high(BufferedImage im, int h) { return im == null ? null : of(im, Math.max(1, im.getWidth() * h / Math.max(1, im.getHeight())), h); }
  /** The art greyed as Swing greys a disabled button's icon, at w x h, sharp on a scaled screen. */
  public static ImageIcon disabled(BufferedImage im, int w, int h) {
    if (im == null) return null;
    Image g = GrayFilter.createDisabledImage(im); new ImageIcon(g);   // loaded now
    BufferedImage b = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D q = b.createGraphics(); q.drawImage(g, 0, 0, null); q.dispose();
    return of(b, w, h);
  }

  @Override public int getIconWidth() { return w; }
  @Override public int getIconHeight() { return h; }

  @Override public synchronized void paintIcon(Component c, Graphics g, int x, int y) {
    double s = g instanceof Graphics2D ? ((Graphics2D) g).getTransform().getScaleX() : 1;
    if (s <= 1.05 || full.getWidth() <= w * 1.05) { super.paintIcon(c, g, x, y); return; }
    if (dev == null || devScale != s) {
      int dw = (int) Math.round(w * s), dh = (int) Math.round(h * s);
      dev = dw >= full.getWidth() || dh >= full.getHeight() ? full : scaled(full, dw, dh);
      devScale = s;
    }
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g2.drawImage(dev, x, y, w, h, null);
    } finally { g2.dispose(); }
  }

  /** src at w x h, made here and now: halved step by step, then the last step (a smooth reduction, never half-made). */
  static BufferedImage scaled(BufferedImage src, int w, int h) {
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) cur = drawn(cur, cur.getWidth() / 2, cur.getHeight() / 2);
    return drawn(cur, w, h);
  }
  private static BufferedImage drawn(BufferedImage src, int w, int h) {
    BufferedImage o = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = o.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(src, 0, 0, o.getWidth(), o.getHeight(), null); g.dispose();
    return o;
  }
}
