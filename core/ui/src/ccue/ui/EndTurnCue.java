package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.Icon;

/**
 * The button that ends a turn says whether anything is left to do (Mark, 19 Nov 2026, CCA: "too easy to end the turn with
 * pending combats. End turn (RED) when combats still available; green when ready (allow for colour blind)"). Waiting: a red
 * octagon with "!" and the game's words naming what is left (e.g. "Finish combat (2 units can still battle)"); ready: a
 * green disc with a tick. Shape, symbol and words carry the meaning as well as the colour. Game-neutral: the game decides
 * what is left and supplies the words (docs/standards.md, "End turn says what is left").
 */
public final class EndTurnCue {
  private EndTurnCue() {}
  public static final Color WAIT = new Color(0xc0392b), READY = new Color(0x2e8b47);
  /** Text colours dark enough on a light button (the colour repeats the icon; the words carry the meaning). */
  public static final Color WAIT_TEXT = new Color(0x9b1c10), READY_TEXT = new Color(0x1e6b33);

  /** The icon for a button whose text is about {@code fontSize} points: waiting (true) or ready (false). */
  public static Icon icon(boolean waiting, int fontSize) {
    final int s = Math.max(14, Math.round(fontSize * 1.35f));
    return new Icon() {
      public int getIconWidth() { return s; }
      public int getIconHeight() { return s; }
      public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(x, y);
        Shape body;
        if (waiting) {   // an octagon, as a stop sign
          Path2D p = new Path2D.Double(); double r = s / 2.0, k = r * 0.414;
          double[][] pts = { { -k, -r }, { k, -r }, { r, -k }, { r, k }, { k, r }, { -k, r }, { -r, k }, { -r, -k } };
          for (int i = 0; i < pts.length; i++) { double px = r + pts[i][0], py = r + pts[i][1]; if (i == 0) p.moveTo(px, py); else p.lineTo(px, py); }
          p.closePath(); body = p;
        } else body = new Ellipse2D.Double(0, 0, s, s);
        g.setColor(waiting ? WAIT : READY); g.fill(body);
        g.setColor(Color.WHITE); g.setStroke(new BasicStroke(Math.max(1.6f, s / 8f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (waiting) { g.draw(new Line2D.Double(s / 2.0, s * 0.24, s / 2.0, s * 0.56)); g.fill(new Ellipse2D.Double(s / 2.0 - s / 14.0, s * 0.68, s / 7.0, s / 7.0)); }
        else { Path2D t = new Path2D.Double(); t.moveTo(s * 0.26, s * 0.52); t.lineTo(s * 0.44, s * 0.70); t.lineTo(s * 0.76, s * 0.32); g.draw(t); }
        g.dispose();
      }
    };
  }
}
