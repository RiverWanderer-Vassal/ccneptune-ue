package ccue.ui;

import java.awt.*;
import java.awt.geom.Point2D;
import java.util.List;
import javax.swing.*;

/**
 * Choices beside the unit (core standard "Choices beside the unit", from CCN UE #130; Mark, 9 Nov 2026: "the button &
 * reaction card prompts are disjointed from the main action"; for every module from the 29 Dec 2026 review). For a
 * decision about one unit (a reaction, battle back, flags to ignore, a bonus attack, taking ground, a Leader check), an
 * option moves the prompt's buttons into a parchment bubble beside the unit on the battlefield; the bar keeps the line
 * of text. The bubble sits to the unit's right, else its left, below or above, clear of the units in the battle and
 * inside the battlefield, and follows a zoom or a pan (call {@link #place} after each paint).
 */
public final class ChoiceBubble {
  private ChoiceBubble() {}
  /** The bubble: a rounded parchment panel with a soft shadow, laying its buttons out in a row. */
  public static JPanel panel() {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4)) {
      @Override protected void paintComponent(Graphics g0) {
        Graphics2D g2 = (Graphics2D) g0.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(new Color(0, 0, 0, 70)); g2.fillRoundRect(3, 4, getWidth() - 4, getHeight() - 4, 14, 14);   // a soft shadow
        g2.setColor(new Color(0xf6f0dc)); g2.fillRoundRect(0, 0, getWidth() - 4, getHeight() - 4, 14, 14);
        g2.setColor(new Color(0x8c7a52)); g2.setStroke(new BasicStroke(1.6f)); g2.drawRoundRect(0, 0, getWidth() - 5, getHeight() - 5, 14, 14);
        g2.dispose();
      }
    };
    p.setOpaque(false); p.setBorder(BorderFactory.createEmptyBorder(2, 4, 6, 8));
    return p;
  }
  /** Moves the bar's buttons into the bubble and puts it on the battlefield (null layout); false when there are none. */
  public static boolean show(JPanel bar, JPanel bubble, JComponent board) {
    Component[] cs = bar.getComponents();
    if (cs.length == 0) return false;
    for (Component x : cs) { bar.remove(x); bubble.add(x); }
    board.setLayout(null); board.add(bubble);
    bubble.setSize(bubble.getPreferredSize());
    bar.revalidate(); bar.repaint(); bubble.revalidate(); board.repaint();
    return true;
  }
  /** Takes the bubble off the battlefield and empties it. */
  public static void hide(JPanel bubble) {
    if (bubble.getParent() != null) { Container p = bubble.getParent(); p.remove(bubble); p.repaint(); }
    bubble.removeAll();
  }
  /**
   * Where the bubble goes: beside the unit at screen (sx, sy) with hex radius rr on screen, clear of the keep points
   * (the units in the battle, each kept 0.8 rr round), inside a w x h battlefield (4 px margin): right, left, below,
   * above, the first that is inside and clear, else the right, pulled inside.
   */
  public static Rectangle place(Dimension ps, double sx, double sy, double rr, List<? extends Point2D> keep, int w, int h) {
    int[][] tries = { { (int) Math.round(sx + rr * 0.95), (int) Math.round(sy - ps.height / 2.0) }, { (int) Math.round(sx - rr * 0.95 - ps.width), (int) Math.round(sy - ps.height / 2.0) },
        { (int) Math.round(sx - ps.width / 2.0), (int) Math.round(sy + rr * 1.0) }, { (int) Math.round(sx - ps.width / 2.0), (int) Math.round(sy - rr * 1.0 - ps.height) } };
    int x = tries[0][0], y = tries[0][1];
    for (int[] t : tries) {
      Rectangle cand = new Rectangle(t[0], t[1], ps.width, ps.height);
      boolean inside = cand.x >= 4 && cand.y >= 4 && cand.getMaxX() <= w - 4 && cand.getMaxY() <= h - 4;
      boolean clear = true; for (Point2D k : keep) if (cand.intersects(k.getX() - rr * 0.8, k.getY() - rr * 0.8, rr * 1.6, rr * 1.6)) clear = false;
      if (inside && clear) { x = t[0]; y = t[1]; break; }
    }
    x = Math.max(4, Math.min(x, w - ps.width - 4)); y = Math.max(4, Math.min(y, h - ps.height - 4));
    return new Rectangle(x, y, ps.width, ps.height);
  }
  /** Answer buttons on the left or right (core standard; CCN, Mark 22 Dec 2026: "a left hand mode that reverses the
   *  order to put the buttons from the left"): the answers as ordered for the right-hand end, turned round for the left
   *  so the way on comes first. */
  public static <T> List<T> answerOrder(List<T> rightHanded, boolean left) {
    List<T> o = new java.util.ArrayList<>(rightHanded);
    if (left) java.util.Collections.reverse(o);
    return o;
  }
}
