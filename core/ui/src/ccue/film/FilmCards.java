package ccue.film;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

/** A film's cards: the title card, the result and the credits, as lines of {style, text[, {@link #LATE}]} centred across
 *  the frame (core "Battle film title card", "The battle in figures"). Styles: T title, D the battle's date, B body, V
 *  gold body, S small italic, H heading, R result, G gap. Every line keeps to one line, its font made smaller to fit
 *  (Mark, 2 Dec 2026: "reduce font size to fit if need be"): the title and date as small as it takes, any other line
 *  wrapping only if it would fall below 60% of its size. From CCN UE 0.1.298. */
public final class FilmCards {
  private FilmCards() { }
  /** A line drawn only once the card's late part has faded in (when and who played). */
  public static final String LATE = "late";
  public static final Color GOLD = new Color(0xd9a520);

  public static Font lineFont(String st, double u) {
    switch (st) {
      case "T": return new Font(Font.SERIF, Font.BOLD, (int) Math.round(64 * u));
      case "R": return new Font(Font.SERIF, Font.BOLD, (int) Math.round(44 * u));
      case "D": return new Font(Font.SERIF, Font.PLAIN, (int) Math.round(38 * u));
      case "H": return new Font(Font.SERIF, Font.BOLD, (int) Math.round(34 * u));
      case "S": return new Font(Font.SERIF, Font.ITALIC, (int) Math.round(28 * u));
      case "G": return new Font(Font.SERIF, Font.PLAIN, (int) Math.round(22 * u));
      default: return new Font(Font.SERIF, Font.PLAIN, (int) Math.round(34 * u));
    }
  }
  public static Color lineColour(String st) { return st.equals("D") ? new Color(0xe8e0c8) : st.equals("T") || st.equals("V") || st.equals("H") ? GOLD : st.equals("S") ? new Color(0xd8d0bc) : Color.WHITE; }
  /** A line's font: shrunk to fit 80% of the width (see the class note). */
  public static Font cardFont(Graphics2D gr, String[] l, double u, int w) {
    Font f = lineFont(l[0], u);
    int min = l[0].equals("T") || l[0].equals("D") ? (int) Math.round(16 * u) : Math.max((int) Math.round(16 * u), (int) Math.round(f.getSize() * 0.6));
    return FilmText.fitFont(gr, f, l[1], (int) (w * 0.8), min);
  }
  public static int linesHeight(Graphics2D gr, List<String[]> lines, double u, int w) {
    int n = 0; for (String[] l : lines) { FontMetrics fm = gr.getFontMetrics(cardFont(gr, l, u, w)); n += FilmText.wrap(l[1], fm, (int) (w * 0.8)).size() * (int) (fm.getHeight() * 1.15); }
    return n;
  }
  /** The lines centred across the frame, the block centred in [y, y + areaH) (areaH &lt; 0: from y down); {@code hideLate}:
   *  the lines marked {@link #LATE} keep their place but are not drawn yet. */
  public static void drawLines(Graphics2D gr, List<String[]> lines, double u, int y, int areaH, int w, boolean hideLate) { drawLines(gr, lines, u, 0, y, areaH, w, hideLate); }
  /** As above, centred across the band {@code x} to {@code x + w} rather than from the frame's left edge. */
  public static void drawLines(Graphics2D gr, List<String[]> lines, double u, int x, int y, int areaH, int w, boolean hideLate) {
    if (x != 0) { Graphics2D t = (Graphics2D) gr.create(); t.translate(x, 0); try { drawLines(t, lines, u, 0, y, areaH, w, hideLate); } finally { t.dispose(); } return; }
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    int total = linesHeight(gr, lines, u, w), cy = areaH < 0 ? y : y + Math.max(0, (areaH - total) / 2);
    for (String[] l : lines) {
      Font f = cardFont(gr, l, u, w); gr.setFont(f); FontMetrics fm = gr.getFontMetrics();
      for (String part : FilmText.wrap(l[1], fm, (int) (w * 0.8))) {
        int lh = (int) (fm.getHeight() * 1.15);
        if (!part.isEmpty() && !(hideLate && l.length > 2 && LATE.equals(l[2]))) { gr.setColor(new Color(0, 0, 0, 160)); gr.drawString(part, (w - fm.stringWidth(part)) / 2 + 2, cy + fm.getAscent() + 2); gr.setColor(lineColour(l[0])); gr.drawString(part, (w - fm.stringWidth(part)) / 2, cy + fm.getAscent()); }
        cy += lh;
      }
    }
  }
  /** A card over a picture: the picture darkened down to {@code areaH}, the lines centred there. */
  public static BufferedImage card(BufferedImage back, List<String[]> lines, int areaH, double u, int alphaDark) {
    BufferedImage c = FilmText.copy(back); Graphics2D gr = c.createGraphics();
    gr.setColor(new Color(16, 18, 14, alphaDark)); gr.fillRect(0, 0, c.getWidth(), areaH);
    drawLines(gr, lines, u, 0, areaH, c.getWidth(), false); gr.dispose(); return c;
  }
}
