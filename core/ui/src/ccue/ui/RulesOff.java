package ccue.ui;

import java.awt.*;

/**
 * The Rules OFF mark (core standards "Play levels are core" and "The Rules OFF strip turns the rules back on"; Mark,
 * 17 and 20 Nov 2026): while a side plays in Manual, a red edge round the battlefield and a red strip at its top with an
 * open padlock and the words (the reason given when the rules were turned off after a dash), wrapped, never cut. A click
 * on the strip offers the rules back (the game's Turn rules on… check); the pointer is a hand over it and its hover says
 * so. From CCN UE ({@code BoardCanvas.paintRulesOff}) in core v0.131.0.
 */
public final class RulesOff {
  private RulesOff() {}
  public static final Color RED = new Color(0xc0, 0x2a, 0x22);

  /**
   * Paints the edge and strip on a battlefield w x h (screen units, after everything else) and returns the strip's
   * bounds, for the click and the hover. text: the game's "Rules OFF" words; why: the reason given, or null.
   */
  public static Rectangle paint(Graphics2D sg, int w0, int h0, String text, String why) {
    sg.setColor(RED); sg.setStroke(new BasicStroke(5f)); sg.drawRect(2, 2, w0 - 5, h0 - 5);
    String t = text + (why == null || why.isEmpty() ? "" : "  \u2014  " + why);
    Font f = new Font("SansSerif", Font.BOLD, 13); sg.setFont(f); FontMetrics fm = sg.getFontMetrics();
    int maxW = Math.max(120, w0 - 140);
    int tw = TextFit.widest(fm, t, maxW), nl = TextFit.count(fm, t, maxW);   // a long reason wraps and the strip grows (core "Wrap, never truncate")
    int w = tw + 44, h = fm.getHeight() * nl + 10, x = (w0 - w) / 2, y = 6;
    sg.setColor(RED); sg.fillRoundRect(x, y, w, h, 10, 10);
    // an open padlock: the rules unlocked
    int lx = x + 12, ly = y + h / 2 - 2;
    sg.setColor(Color.WHITE); sg.fillRoundRect(lx, ly, 13, 10, 3, 3);
    sg.setStroke(new BasicStroke(2f)); sg.drawArc(lx + 6, ly - 9, 10, 14, 0, 180);
    TextFit.draw(sg, t, x + 32, y + 5 + fm.getAscent(), tw, -1);
    return new Rectangle(x, y, w, h);
  }
}
