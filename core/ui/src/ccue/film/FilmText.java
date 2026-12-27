package ccue.film;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Text and picture helpers every film uses: wrapping (never cutting: core "Wrap, never truncate"), fitting a line to a
 *  width, sharing one line between pieces, and copying or blending frames. */
public final class FilmText {
  private FilmText() { }

  /** The text's lines within {@code width}; a "\n" starts a new line; a word longer than the width has a line of its own. */
  public static List<String> wrap(String text, FontMetrics fm, int width) {
    List<String> out = new ArrayList<>();
    for (String para : (text == null ? "" : text).split("\n")) {
      StringBuilder line = new StringBuilder();
      for (String word : para.split(" ")) {
        String trial = line.length() == 0 ? word : line + " " + word;
        if (fm.stringWidth(trial) <= width || line.length() == 0) { line.setLength(0); line.append(trial); }
        else { out.add(line.toString()); line.setLength(0); line.append(word); }
      }
      out.add(line.toString());
    }
    return out;
  }
  /** The font made smaller, a point at a time down to {@code min}, until the text fits the width. */
  public static Font fitFont(Graphics2D g, Font f, String t, int width, int min) {
    Font c = f;
    while (c.getSize() > min && g.getFontMetrics(c).stringWidth(t) > width) c = c.deriveFont((float) (c.getSize() - 1));
    return c;
  }
  /** The text cut to the width with an ellipsis (only where a film's standard allows it, such as its side panels). */
  public static String ellipsize(String t, FontMetrics fm, int width) {
    if (fm.stringWidth(t) <= width) return t;
    String e = "\u2026"; int n = t.length();
    while (n > 0 && fm.stringWidth(t.substring(0, n).trim() + e) > width) n--;
    return n == 0 ? e : t.substring(0, n).trim() + e;
  }
  /** Pieces sharing one line, joined by {@code sep}: a piece shorter than its fair share keeps its whole text and leaves
   *  the rest to the others; a longer one is cut to its share with an ellipsis. */
  public static String fairShare(String[] parts, String sep, FontMetrics fm, int width) {
    List<String> ps = new ArrayList<>(); for (String x : parts) if (x != null && !x.isEmpty()) ps.add(x);
    String all = String.join(sep, ps);
    if (ps.size() < 2 || fm.stringWidth(all) <= width) return ps.size() == 1 ? ellipsize(ps.get(0), fm, width) : all;
    int room = width - fm.stringWidth(sep) * (ps.size() - 1);
    int[] want = new int[ps.size()], give = new int[ps.size()]; boolean[] done = new boolean[ps.size()];
    for (int i = 0; i < ps.size(); i++) want[i] = fm.stringWidth(ps.get(i));
    int left = room, open = ps.size();
    for (boolean changed = true; changed && open > 0; ) {   // the short ones first take what they need
      changed = false; int share = left / open;
      for (int i = 0; i < ps.size(); i++) if (!done[i] && want[i] <= share) { give[i] = want[i]; done[i] = true; left -= want[i]; open--; changed = true; }
    }
    for (int i = 0; i < ps.size(); i++) if (!done[i]) give[i] = left / Math.max(1, open);
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < ps.size(); i++) { if (i > 0) b.append(sep); b.append(ellipsize(ps.get(i), fm, give[i])); }
    return b.toString();
  }
  /** A copy as a video frame (3-byte BGR, what the encoder takes). */
  public static BufferedImage copy(BufferedImage im) {
    BufferedImage c = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g = c.createGraphics(); g.drawImage(im, 0, 0, null); g.dispose(); return c;
  }
  /** {@code b} over {@code a} at {@code t} (0: a, 1: b). */
  public static BufferedImage blend(BufferedImage a, BufferedImage b, double t) {
    BufferedImage o = copy(a); Graphics2D g = o.createGraphics();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, t)))); g.drawImage(b, 0, 0, null); g.dispose();
    return o;
  }
  /** A subtitle file's time ("00:01:02,345"). */
  public static String srtTime(double t) {
    long ms = Math.round(t * 1000);
    return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000);
  }
}
