package ccue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Counts as icons with their number (core standard "Side bar counts as icons; no cut-off text"; Mark, 14 and 19 Nov 2026:
 * "use the games counter image for an icon"): each hand as a small card back of its own deck, each national counter as
 * its own counter, then its number; hovering one gives it in words with its picture large. Seats' hands (Epic, team
 * play) carry a short seat tag before their group. From CCN UE ({@code GamePanel.paintCounts}, {@code GameFilm.countIcon})
 * in core v0.133.0; the game supplies the pictures, numbers, words and tag text.
 */
public final class CountIcons {
  private CountIcons() { }

  /** Draws an icon where the game has no art for it (x, top, w, h, compact). */
  public interface Drawn { void paint(Graphics2D g, int x, int top, int w, int h, boolean compact); }

  /** One count. */
  public static final class Count {
    public final String kind, words, seat, seatTag; public final int n; public final boolean card;
    public final BufferedImage art; public final Drawn drawn;
    /**
     * kind: the game's id (for caches); n: the number; words: its hover ("Command cards in hand: 5"); card: a card back
     * (narrow) rather than a counter; art: the back or counter picture (null: drawn); drawn: the stand-in (null: a plain
     * blue card); seat, seatTag: the seat whose hand it is and its short tag (null: the side's own).
     */
    public Count(String kind, int n, String words, boolean card, BufferedImage art, Drawn drawn, String seat, String seatTag) {
      this.kind = kind; this.n = n; this.words = words; this.card = card; this.art = art; this.drawn = drawn; this.seat = seat; this.seatTag = seatTag;
    }
  }

  public static Font countFont(boolean compact) { return new Font("SansSerif", Font.BOLD, compact ? 10 : 12); }
  public static Font tagFont(boolean compact) { return new Font("SansSerif", Font.BOLD, compact ? 9 : 11); }
  public static int iconW(Count k, boolean compact) { return k.card ? (compact ? 9 : 11) : k.art != null ? (compact ? 13 : 15) : (compact ? 11 : 13); }
  public static int iconH(boolean compact) { return compact ? 13 : 15; }
  /** The width of k's seat tag where it starts a seat's group (after prev), else 0. */
  public static int tagW(FontMetrics tfm, Count k, Count prev) {
    if (k.seat == null || (prev != null && k.seat.equals(prev.seat))) return 0;
    return tfm.stringWidth(k.seatTag) + 3;
  }
  public static int width(Graphics2D gr, List<Count> l, boolean compact) {
    int w = 0; FontMetrics fm = gr.getFontMetrics(countFont(compact)), tfm = gr.getFontMetrics(tagFont(compact)); Count prev = null;
    for (Count k : l) {
      int tw = tagW(tfm, k, prev);
      w += (w > 0 ? (compact ? 6 : 8) + (tw > 0 && prev != null ? (compact ? 4 : 6) : 0) : 0) + tw + iconW(k, compact) + 3 + fm.stringWidth(String.valueOf(k.n));
      prev = k;
    }
    return w;
  }
  /** A counter at twice the icon's size, area-averaged once (a 92 px counter drawn straight at 15 px shimmers). */
  static final Map<String, BufferedImage> ICONS = new java.util.concurrent.ConcurrentHashMap<>();
  public static BufferedImage icon(String kind, BufferedImage src, int size) {
    if (src == null) return null;
    return ICONS.computeIfAbsent(kind + size + "@" + System.identityHashCode(src), key -> {
      Image sc = src.getScaledInstance(size * 2, size * 2, Image.SCALE_AREA_AVERAGING);
      BufferedImage out = new BufferedImage(size * 2, size * 2, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = out.createGraphics(); g2.drawImage(sc, 0, 0, null); g2.dispose(); return out;
    });
  }
  /** The icons from x along the text's baseline; tip (may be null) gets each item's area and count (seat tags: a count
   *  whose kind is null and words the seat). Returns the width used. */
  public static int paint(Graphics2D gr, List<Count> l, int x, int baseY, boolean compact, BiConsumer<Rectangle, Count> tip) {
    Font f = countFont(compact); FontMetrics fm = gr.getFontMetrics(f);
    int ih = iconH(compact), x0 = x; FontMetrics tfm = gr.getFontMetrics(tagFont(compact)); Count prev = null;
    for (Count k : l) {
      int tw = tagW(tfm, k, prev);
      if (x > x0) x += (compact ? 6 : 8) + (tw > 0 && prev != null ? (compact ? 4 : 6) : 0);   // a little more between seats
      prev = k;
      if (tw > 0) {   // the seat's tag, then its hands
        gr.setFont(tagFont(compact)); gr.setColor(new Color(255, 230, 160)); gr.drawString(k.seatTag, x, baseY);
        if (tip != null) tip.accept(new Rectangle(x - 2, baseY - ih, tw, ih + 4), new Count(null, 0, k.seat, false, null, null, k.seat, k.seatTag));
        x += tw;
      }
      int iw = iconW(k, compact), top = baseY - ih + 2;
      Graphics2D q = (Graphics2D) gr.create(); q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      if (k.card) {
        if (k.art != null) q.drawImage(k.art, x, top, iw, ih, null); else { q.setColor(new Color(40, 60, 120)); q.fillRect(x, top, iw, ih); }
        q.setColor(new Color(0, 0, 0, 90)); q.drawRect(x, top, iw - 1, ih - 1);   // no light rim: a hairline in the card's own dark edge
      } else if (k.art != null) {
        q.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY); q.drawImage(icon(k.kind, k.art, ih), x, top, iw, ih, null);
      } else if (k.drawn != null) k.drawn.paint(q, x, top, iw, ih, compact);
      q.dispose();
      String n = String.valueOf(k.n);
      gr.setFont(f); gr.setColor(Color.WHITE); gr.drawString(n, x + iw + 3, baseY);
      int w = iw + 3 + fm.stringWidth(n);
      if (tip != null) tip.accept(new Rectangle(x - 2, top - 2, w + 4, ih + 4), k);
      x += w;
    }
    return x - x0;
  }

  /** A film's top bar: a card back (already scaled to iw × ih, or null: a parchment card) and its number, from x in the
   *  band y..y+bh, with a soft shadow; measure: only how far it reaches. Returns where it ends. */
  public static int film(Graphics2D gr, BufferedImage back, String n, int x, int y, int bh, int iw, int ih, int gap, Color ink, Color blank, FontMetrics hf, boolean measure) {
    if (!measure) {
      Rectangle icon = filmIcon(x, y, bh, iw, ih);
      if (back != null) { Graphics2D ig = (Graphics2D) gr.create(); ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        ig.setColor(new Color(0, 0, 0, 110)); ig.fillRoundRect(icon.x + 3, icon.y + 3, iw, ih, 6, 6); ig.drawImage(back, icon.x, icon.y, null); ig.dispose(); }
      else { gr.setColor(blank); gr.fillRoundRect(icon.x, icon.y, iw, ih, 6, 6); }
      gr.setFont(hf.getFont()); gr.setColor(ink); gr.drawString(n, x + iw + gap, y + (bh + hf.getAscent() - hf.getDescent()) / 2);
    }
    return x + iw + gap + hf.stringWidth(n);
  }
  /** Where film's icon stands. */
  public static Rectangle filmIcon(int x, int y, int bh, int iw, int ih) { return new Rectangle(x, y + (bh - ih) / 2, iw, ih); }
}
