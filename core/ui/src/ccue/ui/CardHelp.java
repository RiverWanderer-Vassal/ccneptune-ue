// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;

/** The "?" help mark on a special card (CCN's Tactician cards since 1 Dec 2026, Mark: "A tooltip that helps the player
 *  understand how to use each tactician card in the module ... a help symbol '?'"; for Samurai Battles' Dragon cards and
 *  every game's special cards, Mark 30 Dec 2026: "dragon cards should have information (help) icons bottom right, like
 *  Tactician cards in CCN"). It sits at the bottom right of the part of the card that shows (top left covered the title),
 *  so it stays in sight when cards overlap down a column or across a row. Hovering it explains the card; a click on it
 *  does nothing (the game checks {@link #place}'s rectangle before treating a click as a play). */
public final class CardHelp {
  private CardHelp() {}

  /** Where the mark goes on {@code card}, of which only {@code visW} x {@code visH} from its top left is not under the next card. */
  public static Rectangle place(Rectangle card, int visW, int visH) {
    int sz = Math.max(14, Math.min(20, card.width / 5));
    return new Rectangle(Math.max(card.x + 1, card.x + Math.min(card.width, visW) - sz - 4),
                         Math.max(card.y + 1, card.y + Math.min(card.height, visH) - sz - 4), sz, sz);
  }

  /** Draws the mark at {@link #place} and returns its rectangle (keep it for hover and click checks). */
  public static Rectangle paint(Graphics2D gr, Rectangle card, int visW, int visH) {
    Rectangle q = place(card, visW, visH);
    Graphics2D h = (Graphics2D) gr.create();
    h.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    h.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    h.setColor(new Color(30, 40, 70, 200)); h.fillOval(q.x, q.y, q.width, q.height);
    h.setColor(new Color(255, 255, 255, 220)); h.setStroke(new BasicStroke(1.2f)); h.drawOval(q.x, q.y, q.width - 1, q.height - 1);
    h.setFont(new Font("SansSerif", Font.BOLD, q.height - 5)); FontMetrics fm = h.getFontMetrics();
    h.drawString("?", q.x + (q.width - fm.stringWidth("?")) / 2, q.y + (q.height + fm.getAscent() - fm.getDescent()) / 2);
    h.dispose();
    return q;
  }
}
