package ccue.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.*;
import javax.swing.text.View;

/**
 * On-screen text is wrapped, never cut (core standard "Wrap, never truncate", Mark, 25 Nov 2026: "you are truncating some on
 * screen messages / status labels. Can you wrap instead as a core rule"). A message, status line, label or caption that is
 * too wide for its place goes onto more lines and its box grows; type may shrink a little first, but the words are never
 * cut short with "…". Lifted from CCA UE (ui/TextFit, 0.1.170 on) in core v0.58.0; CCN has the same file.
 *
 * {@link #CUTS} records any text that still could not be shown whole (a place with no room to grow), and {@link #scan}
 * finds Swing labels and buttons whose text Swing would cut; a game's WrapCheck fails on either (CCA harness/ccaue/ui/WrapCheck, CCN harness/WrapCheck).
 */
public final class TextFit {
  private TextFit() {}

  /** Text that could not be shown whole: "where: text". Kept short; the checks read it. */
  public static final List<String> CUTS = Collections.synchronizedList(new ArrayList<>());
  public static void cut(String where, String t) { if (CUTS.size() < 200) CUTS.add(where + ": " + t); }

  /** The text broken into lines no wider than w: at spaces (and after "/" or "-"), a word wider than w broken between
   *  letters. Line breaks in the text are kept. Never adds "…". */
  public static List<String> lines(FontMetrics fm, String t, int w) {
    List<String> out = new ArrayList<>();
    if (t == null) return out;
    w = Math.max(1, w);
    for (String para : t.split("\n", -1)) {
      if (fm.stringWidth(para) <= w) { out.add(para); continue; }
      String line = "";
      int i = 0, n = para.length();
      while (i < n) {
        int j = i;   // the next word, with the break it ends on
        while (j < n && para.charAt(j) != ' ' && para.charAt(j) != '/' && para.charAt(j) != '-') j++;
        if (j < n && para.charAt(j) != ' ') j++;
        String word = para.substring(i, j);
        int k = j; while (k < n && para.charAt(k) == ' ') k++;
        String trial = line + word;
        if (fm.stringWidth(trial) <= w) line = trial;
        else if (line.isEmpty()) {   // one word wider than the line: break it between letters
          int c = word.length();
          while (c > 1 && fm.stringWidth(word.substring(0, c)) > w) c--;
          out.add(word.substring(0, c)); j = i + c; k = j;
        } else { out.add(line.trim()); line = ""; continue; }
        if (k > j && !line.isEmpty()) line += " ";
        i = k;
      }
      if (!line.trim().isEmpty() || out.isEmpty()) out.add(line.trim());
    }
    return out;
  }

  /** How many lines the text takes at width w. */
  public static int count(FontMetrics fm, String t, int w) { return lines(fm, t, w).size(); }

  /** The font made smaller, half a point at a time down to min, until the text fits one line of width w (it may still not). */
  public static Font shrink(Graphics g, Font f, String t, int w, float min) {
    while (t != null && g.getFontMetrics(f).stringWidth(t) > w && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
    return f;
  }

  /** The font that fits the text in at most maxLines lines of width w, shrinking down to min (it may still need more). */
  public static Font fitLines(Graphics g, Font f, String t, int w, int maxLines, float min) {
    while (t != null && count(g.getFontMetrics(f), t, w) > maxLines && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
    return f;
  }

  /** Draws the text wrapped to width w, the first baseline at y; align -1 left of x, 0 centred in [x, x + w], 1 right
   *  ending at x + w. Every line is drawn. Returns how many lines it took. */
  public static int draw(Graphics2D g, String t, double x, double y, double w, int align) {
    FontMetrics fm = g.getFontMetrics(); List<String> ls = lines(fm, t, (int) Math.floor(w));
    double yy = y;
    for (String l : ls) {
      double lx = align < 0 ? x : align == 0 ? x + (w - fm.stringWidth(l)) / 2.0 : x + w - fm.stringWidth(l);
      g.drawString(l, (float) lx, (float) yy);
      yy += fm.getHeight();
    }
    return ls.size();
  }

  /** The widest line of the text wrapped at w. */
  public static int widest(FontMetrics fm, String t, int w) { int m = 0; for (String l : lines(fm, t, w)) m = Math.max(m, fm.stringWidth(l)); return m; }

  /** Swing's own labels and buttons under root (that are showing in its layout) whose text Swing would cut short with "...",
   *  or whose wrapped (html) text is taller than the label: "class 'text' (needs W×H, has w×h)". */
  public static List<String> scan(Component root) {
    List<String> out = new ArrayList<>(); scan(root, out); return out;
  }
  private static void scan(Component c, List<String> out) {
    if (!c.isVisible() || c.getWidth() <= 0 || c.getHeight() <= 0) return;
    String why = cutBy(c);
    if (why != null) out.add(why);
    if (c instanceof JScrollPane) { scan(((JScrollPane) c).getViewport(), out); return; }
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) scan(k, out);
  }
  /** Client property of a label or button that paints its own text with TextFit (and records its own cuts). */
  public static final String PAINTS_OWN = "TextFit.paintsOwn";
  /** Why Swing would not show this label's or button's text whole, or null. */
  public static String cutBy(Component c) {
    String text; Icon icon; JComponent jc;
    int va, ha, vtp, htp, gap;
    if (c instanceof JLabel) { JLabel l = (JLabel) c; jc = l; text = l.getText(); icon = l.getIcon(); va = l.getVerticalAlignment(); ha = l.getHorizontalAlignment(); vtp = l.getVerticalTextPosition(); htp = l.getHorizontalTextPosition(); gap = l.getIconTextGap(); }
    else if (c instanceof AbstractButton && !(c instanceof JMenuItem)) { AbstractButton b = (AbstractButton) c; jc = b; text = b.getText(); icon = b.getIcon(); va = b.getVerticalAlignment(); ha = b.getHorizontalAlignment(); vtp = b.getVerticalTextPosition(); htp = b.getHorizontalTextPosition(); gap = b.getIconTextGap(); }
    else return null;
    if (text == null || text.trim().isEmpty() || Boolean.TRUE.equals(jc.getClientProperty(PAINTS_OWN))) return null;
    Insets in = jc.getInsets();
    Rectangle view = new Rectangle(in.left, in.top, jc.getWidth() - in.left - in.right, jc.getHeight() - in.top - in.bottom);
    View v = (View) jc.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
    String plain = text;
    if (v != null) {   // html: wrapped by Swing to the width it is given; too short a label cuts the last lines off
      float pw = v.getMinimumSpan(View.X_AXIS);
      v.setSize(Math.max(1, view.width), 0); float ph = v.getPreferredSpan(View.Y_AXIS);
      if (ph > view.height + 2 || pw > view.width + 2) return describe(c, plain, (int) pw, (int) ph);
      return null;
    }
    FontMetrics fm = jc.getFontMetrics(jc.getFont());
    Rectangle ir = new Rectangle(), tr = new Rectangle();
    String shown = SwingUtilities.layoutCompoundLabel(jc, fm, text, icon, va, ha, vtp, htp, view, ir, tr, text == null ? 0 : gap);
    if (!shown.equals(text)) return describe(c, plain, fm.stringWidth(text) + (icon == null ? 0 : icon.getIconWidth() + gap), fm.getHeight());
    return null;
  }
  private static String describe(Component c, String text, int w, int h) {
    String t = text.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    if (t.length() > 90) t = t.substring(0, 90) + "[...]";
    return c.getClass().getSimpleName() + (c.getName() != null ? "#" + c.getName() : "") + " '" + t + "' (needs " + w + "x" + h + ", has " + c.getWidth() + "x" + c.getHeight() + ")";
  }

  /** A label for html text that wraps to the width its layout gives it and asks for the height the wrapped lines take
   *  (a plain html JLabel asks for the height of its unwrapped lines and so, made narrower, loses its last lines). */
  public static JLabel wrapLabel(String html) {
    JLabel l = new JLabel(html) {
      @Override public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        View v = (View) getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
        if (v == null || getWidth() <= 0) return d;
        Insets in = getInsets(); int w = getWidth() - in.left - in.right;
        v.setSize(w, 0);
        return new Dimension(Math.min(d.width, getWidth()), (int) Math.ceil(v.getPreferredSpan(View.Y_AXIS)) + in.top + in.bottom);
      }
      int laidW = -1;
      @Override public void setBounds(int x, int y, int w, int h) {   // a new width: the layout above must ask again (its cached sizes are stale)
        super.setBounds(x, y, w, h);
        if (w != laidW) { laidW = w; invalidate(); SwingUtilities.invokeLater(this::revalidate); }
      }
    };
    l.setVerticalAlignment(SwingConstants.TOP);
    return l;
  }
}
