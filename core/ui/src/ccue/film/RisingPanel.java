package ccue.film;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Text in a film's bottom panel, as the interludes' (Mark, 2 Dec 2026, the special rules before the battle: "do it in a
 *  bottom panel like the interlude texts - scrolling each one up fully from the bottom, pause and then clear for the
 *  next"): a heading and its text rise from the panel's foot until all of it shows (a longer text carried on up at
 *  reading pace), then are held and cleared. The game says how long each part takes; this draws a moment of it. */
public final class RisingPanel {
  public final Font head, body; public final Color headColour, ink, paper; public final int sideMargin, pad;
  public RisingPanel(Font head, Font body, Color headColour, Color ink, Color paper, int sideMargin, int pad) {
    this.head = head; this.body = body; this.headColour = headColour; this.ink = ink; this.paper = paper; this.sideMargin = sideMargin; this.pad = pad;
  }
  /** The lines: the heading's ({"H", text}) then the text's ({"B", text}), wrapped to the panel. */
  public List<String[]> lines(Graphics2D g, String heading, String text, int panelW) {
    int maxW = panelW - 2 * sideMargin; List<String[]> l = new ArrayList<>();
    if (heading != null && !heading.isEmpty()) for (String t : FilmText.wrap(heading, g.getFontMetrics(head), maxW)) l.add(new String[] { "H", t });
    if (text != null && !text.isEmpty()) for (String t : FilmText.wrap(text, g.getFontMetrics(body), maxW)) l.add(new String[] { "B", t });
    return l;
  }
  public int height(Graphics2D g, List<String[]> l) { int t = 0; for (String[] x : l) t += g.getFontMetrics("H".equals(x[0]) ? head : body).getHeight(); return t; }
  /** How far the text rises: {until it is all shown or the panel is full, then on up to its end}. */
  public int[] rise(Graphics2D g, List<String[]> l, int panelH) {
    int th = height(g, l), room = panelH - 2 * pad;
    return new int[] { th <= room ? (panelH - th) / 2 + th : panelH - pad, Math.max(0, th - room) };
  }
  /** The panel at (x, y, w, h) with its text risen {@code rise} pixels from its foot; lines fade at its edges. */
  public void paint(Graphics2D g, List<String[]> l, int x, int y, int w, int h, int rise) {
    g.setColor(paper); g.fillRect(x, y, w, h);
    Shape clip0 = g.getClip(); g.clipRect(x, y, w, h);
    int ty = y + h - rise;
    for (String[] s : l) {
      boolean hd = "H".equals(s[0]); Font f = hd ? head : body; FontMetrics fm = g.getFontMetrics(f);
      g.setFont(f); g.setColor(hd ? headColour : ink);
      g.drawString(s[1], x + (w - fm.stringWidth(s[1])) / 2, ty + fm.getAscent()); ty += fm.getHeight();
    }
    g.setClip(clip0);
    int fz = Math.max(1, pad * 7 / 8); Color p1 = new Color(paper.getRed(), paper.getGreen(), paper.getBlue(), 0);
    g.setPaint(new GradientPaint(0, y, paper, 0, y + fz, p1)); g.fillRect(x, y, w, fz);
    g.setPaint(new GradientPaint(0, y + h - fz, p1, 0, y + h, paper)); g.fillRect(x, y + h - fz, w, fz);
  }
}
