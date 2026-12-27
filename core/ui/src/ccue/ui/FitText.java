package ccue.ui;

import java.awt.*;
import javax.swing.*;

/**
 * Message text sized to the screen and to its length (docs/standards.md, "Messages fit the screen"; Mark, 22 Nov 2026:
 * "scaling popups to the available screen size and the length of text to be displayed. max half screen width is probably
 * ok - with it getting wider as half screen hight is exceeded"). Short text keeps its own width; longer text wraps at
 * half the screen's width; text that would then be taller than half the screen widens, a step at a time, up to 90% of
 * the screen, and beyond that scrolls.
 *
 * <pre>  JOptionPane.showMessageDialog(owner, FitText.of(text, owner), title, type);</pre>
 * {@link WindowRules#install} also does this to every plain-text message a JOptionPane shows, before it is laid out.
 */
public final class FitText {
  private FitText() { }

  /** The text as a wrapped, read-only area of the right width (in a scroll pane when even the widest is too tall). */
  public static JComponent of(String text, Component owner) {
    Rectangle sb = Magnifier.usable(owner);
    JTextArea a = new JTextArea(text == null ? "" : text);
    a.setEditable(false); a.setOpaque(false); a.setFocusable(false); a.setBorder(null);
    Font f = UIManager.getFont("OptionPane.messageFont"); if (f == null) f = UIManager.getFont("Label.font"); if (f != null) a.setFont(f);
    Color fg = UIManager.getColor("OptionPane.messageForeground"); if (fg == null) fg = UIManager.getColor("Label.foreground"); if (fg != null) a.setForeground(fg);
    a.setLineWrap(true); a.setWrapStyleWord(true);
    int[] wh = size(a, sb.width, sb.height);
    a.setSize(wh[0], Short.MAX_VALUE); a.setPreferredSize(new Dimension(wh[0], wh[1]));
    if (wh[1] <= sb.height * 0.6) return a;
    JScrollPane sp = new JScrollPane(a, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setBorder(null); sp.setOpaque(false); sp.getViewport().setOpaque(false);
    sp.setPreferredSize(new Dimension(wh[0] + 18, (int) (sb.height * 0.6)));
    return sp;
  }

  /** The width and height for a text area on a screen of sw by sh: see the class comment. */
  static int[] size(JTextArea a, int sw, int sh) {
    a.setLineWrap(true); a.setWrapStyleWord(true);
    FontMetrics fm = a.getFontMetrics(a.getFont());
    int natural = 0; for (String line : a.getText().split("\n", -1)) natural = Math.max(natural, fm.stringWidth(line));
    int w = Math.max(120, Math.min(natural + 4, sw / 2));
    int h = heightAt(a, w);
    while (h > sh / 2 && w < sw * 9 / 10 && w < natural + 4) { w = Math.min(sw * 9 / 10, w + sw / 20); h = heightAt(a, w); }
    return new int[] { w, h };
  }
  static int heightAt(JTextArea a, int w) { a.setSize(w, Short.MAX_VALUE); return a.getPreferredSize().height; }

  /** A JOptionPane's plain-text message made to fit (WindowRules); html and components are left as they are. */
  static void fit(JOptionPane p) {
    Object m = p.getMessage();
    if (!(m instanceof String) || ((String) m).regionMatches(true, 0, "<html>", 0, 6)) return;
    String s = (String) m;
    Rectangle sb = Magnifier.usable(p);
    if (p.getFontMetrics(p.getFont()).stringWidth(s) < sb.width / 2 && s.indexOf('\n') < 0) return;   // short: as Swing shows it
    p.setMessage(of(s, p));
  }
}
