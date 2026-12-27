package ccue.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * A card with the card(s) it became laid over it (docs/standards.md, "Counter-Attack shows the card it copies"; from CCN
 * UE's CardFaces.layered, #158, Mark 10 Nov 2026; one piece for every game, Mark 19 Nov 2026). The copies cascade down
 * and to the right, so the card underneath (Counter-Attack) still shows above and to the left with its title; up to
 * three (a Grand Battle). Game-neutral: the game passes the images and the words.
 */
public final class CardStack {
  private CardStack() {}
  static final Color OVER_EDGE = new Color(255, 255, 255, 235), OVER_FILL = new Color(0x1b2a4a);

  /**
   * @param under   the card played (Counter-Attack)
   * @param faces   the cards it plays, in order (at most three are drawn)
   * @param covered for each face, its name when its own title would be covered by the next face (a section card), else null
   * @param sub     a tag at the foot of the top card (the section it plays in), or null
   */
  public static BufferedImage layered(BufferedImage under, List<BufferedImage> faces, List<String> covered, String sub) {
    return layered(under, faces, covered, sub, 0.30f);
  }
  /**
   * As above, the first face laid lower when the card underneath has its title further down (a game's own card layout:
   * CCA's titles sit under the picture, about 37% down), so that title still shows.
   * @param titleBottom how far down the card underneath its title ends, as a fraction of its height (0.30 the default)
   */
  public static BufferedImage layered(BufferedImage under, List<BufferedImage> faces, List<String> covered, String sub, float titleBottom) {
    if (under == null || faces == null || faces.isEmpty()) return under;
    int n = Math.min(3, faces.size());
    int W = under.getWidth(), H = under.getHeight();
    int dx = Math.round(W * 0.16f), dy = Math.round(H * Math.max(0.30f, Math.min(0.6f, titleBottom))), sx = Math.round(W * 0.10f), sy = Math.round(H * 0.24f);
    int ox = dx + (n - 1) * sx, oy = dy + (n - 1) * sy;
    BufferedImage out = new BufferedImage(Math.max(W, ox + W) + 6, oy + H + 6, BufferedImage.TYPE_INT_ARGB);
    Graphics2D gr = out.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gr.drawImage(under, 0, 0, null);
    int fw = W, x = dx, y = dy;
    for (int k = 0; k < n; k++) {
      BufferedImage face = faces.get(k);
      fw = face.getWidth() * H / face.getHeight();
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(x + 5, y + 6, fw, H, 14, 14);   // a soft shadow under each card laid on top
      gr.drawImage(face, x, y, fw, H, null);
      String nm = covered == null || k >= covered.size() ? null : covered.get(k);
      if (k < n - 1 && nm != null) tag(gr, nm, x + (fw + sx) / 2f, y + sy * 0.55f, fw * 0.8f, H / 14, false);
      x += sx; y += sy;
    }
    x -= sx; y -= sy;
    if (sub != null) tag(gr, sub, x + fw / 2f, y + H * 0.93f, fw * 0.86f, H / 16, true);
    gr.dispose(); return out;
  }
  /** Words in an outline on a pale strip, centred on cx (baseline y when atBase, else centred on y). */
  static void tag(Graphics2D gr, String t, float cx, float y, float maxW, int size, boolean atBase) {
    Font tf = new Font("Serif", Font.BOLD | Font.ITALIC, Math.max(10, size));
    FontMetrics fm = gr.getFontMetrics(tf);
    while (fm.stringWidth(t) > maxW && tf.getSize() > 8) { tf = tf.deriveFont(tf.getSize2D() - 1f); fm = gr.getFontMetrics(tf); }
    float tx = cx - fm.stringWidth(t) / 2f, ty = atBase ? y : y + fm.getAscent() / 2f;
    gr.setColor(new Color(255, 255, 255, atBase ? 150 : 170)); gr.fillRoundRect(Math.round(tx) - 8, Math.round(ty - fm.getAscent()) - 3, fm.stringWidth(t) + 16, fm.getHeight() + 4, 10, 10);
    outline(gr, t, tf, tx, ty, Math.max(1.5f, tf.getSize2D() / 9f));
  }
  public static void outline(Graphics2D g, String t, Font f, float x, float y, float stroke) {
    Shape sh = new TextLayout(t, f, g.getFontRenderContext()).getOutline(AffineTransform.getTranslateInstance(x, y));
    g.setColor(OVER_EDGE); g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(sh);
    g.setColor(OVER_FILL); g.fill(sh);
  }
}
