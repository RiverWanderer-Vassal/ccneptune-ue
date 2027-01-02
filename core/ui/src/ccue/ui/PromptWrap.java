// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The prompt's question wrapped in the room beside its answers, never under them (Mark, 2 Jan 2027: Samurai Battles'
 * "Discard a Dragon card for 1 Honor &amp; Fortune?" ran under a row of card buttons and hid the question he had to
 * answer). From Napoleonics' wrapPrompt/stackPrompt: the question on one line when it fits beside the answers; else
 * wrapped beside them in two lines at most; else (or when the answers leave less than {@link #MIN_TEXT}) the answers go
 * on a row of their own under it and the question takes the whole width. Nothing is cut and nothing shrinks: the
 * question's width is never more than the room it has.
 *
 * The game keeps its own strip: it asks {@link #fit} for the width and whether to stack, lays the answers out
 * accordingly, and its check calls {@link #overlaps} on the laid-out strip (register promptWrap.core, promptWrap.check).
 */
public final class PromptWrap {
  private PromptWrap() {}

  /** Less room than this beside the answers: they go on a row of their own. */
  public static final int MIN_TEXT = 220;

  /** What {@link #fit} decided. */
  public static final class Fit {
    /** The question's wrapping width in pixels, or 0 for one line as long as it is. */
    public final int width;
    /** Whether the answers go on a row of their own under the question. */
    public final boolean stack;
    Fit(int width, boolean stack) { this.width = width; this.stack = stack; }
    @Override public String toString() { return "width " + width + (stack ? ", answers below" : ", answers beside"); }
  }

  /**
   * Sets {@code text} to {@code inner} (HTML without the html tag, or plain text escaped by the caller) wrapped to fit.
   * @param beside   the room for the question left of the answers, in pixels (the strip less the answers, tag, gaps)
   * @param full     the room for the question on a line of its own (the strip less the tag and gaps)
   * @param answers  whether there are answers to stack (no answers: beside is the whole room)
   * @param maxLines the most lines beside the answers before they go below (Napoleonics: 2)
   */
  public static Fit fit(JLabel text, String inner, int beside, int full, boolean answers, int maxLines) {
    if (inner == null) inner = "";
    int iw = text.getIcon() == null ? 0 : text.getIcon().getIconWidth() + text.getIconTextGap();
    if (!answers) beside = full;
    text.setText("<html>" + inner + "</html>");
    if (text.getPreferredSize().width - iw <= beside) return new Fit(0, false);
    boolean stack = false;
    if (answers) {
      if (beside < MIN_TEXT) stack = true;
      else {
        int lineH = text.getFontMetrics(text.getFont()).getHeight();
        JLabel m = new JLabel("<html><div style='width:" + beside + "px'>" + inner + "</div></html>");   // a fresh label: an HTML view measures at its last size
        m.setFont(text.getFont());
        stack = m.getPreferredSize().height > lineH * maxLines + 4 || m.getPreferredSize().width > beside;
      }
    }
    int room = Math.max(1, stack ? full : beside);
    text.setText("<html>" + inner + "</html>");
    if (text.getPreferredSize().width - iw <= room) return new Fit(0, stack);
    int w = room;
    for (int i = 0; i < 6; i++) {   // CSS px and font metrics differ between platforms: measure and shrink until it fits
      text.setText("<html><div style='width:" + w + "px'>" + inner + "</div></html>");
      int over = text.getPreferredSize().width - iw - room;
      if (over <= 0 || w <= 40) break;
      w = Math.max(40, w - over - 4);
    }
    return new Fit(w, stack);
  }

  /**
   * Faults in a laid-out prompt strip: the question lying under any showing button, or cut (narrower or lower than it
   * needs, or past the strip's edge). Call on the real strip at {@link BrowserFrame#CHECK_SIZES}, with
   * {@link BrowserFrame#macFonts}, in the longest languages (register promptWrap.check).
   */
  public static List<String> overlaps(Container strip, JComponent text) {
    List<String> out = new ArrayList<>();
    if (!text.isVisible() || text.getWidth() == 0) return out;
    Rectangle t = SwingUtilities.convertRectangle(text.getParent(), text.getBounds(), strip);
    if (text.getWidth() + 1 < text.getPreferredSize().width) out.add("the question is cut: " + text.getWidth() + " px wide, needs " + text.getPreferredSize().width);
    if (text.getHeight() + 1 < text.getPreferredSize().height) out.add("the question is cut: " + text.getHeight() + " px high, needs " + text.getPreferredSize().height);
    if (t.x < 0 || t.y < 0 || t.x + t.width > strip.getWidth() + 1 || t.y + t.height > strip.getHeight() + 1) out.add("the question runs past the strip's edge");
    List<AbstractButton> bs = new ArrayList<>(); buttons(strip, bs);
    for (AbstractButton b : bs) {
      if (b == text || !b.isShowing() && !b.isVisible()) continue;
      Rectangle r = SwingUtilities.convertRectangle(b.getParent(), b.getBounds(), strip);
      if (r.intersects(t)) out.add("the question lies under the button \"" + plain(b) + "\"");
    }
    return out;
  }
  private static void buttons(Container c, List<AbstractButton> out) {
    for (Component k : c.getComponents()) {
      if (!k.isVisible() || k.getWidth() == 0) continue;
      if (k instanceof AbstractButton) out.add((AbstractButton) k);
      else if (k instanceof Container) buttons((Container) k, out);
    }
  }
  private static String plain(AbstractButton b) {
    String s = b instanceof JButton ? PromptKit.text((JButton) b) : b.getText();
    return s == null ? "" : s.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
  }
}
