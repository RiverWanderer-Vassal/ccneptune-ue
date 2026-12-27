package ccue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.*;

/** Floating enlargement of a card or piece, shown on hover. */
public final class Magnifier {
  private static Popup popup;
  private static Object key;
  private Magnifier() {}

  public static void show(Component owner, Object k, JComponent content, Point screen) { show(owner, k, content, screen, Integer.MAX_VALUE); }
  /** As show, with the card kept left of a screen x (the map's buttons, which must stay clear; from CCN UE, Mark 14 Nov 2026); a card
   *  that would reach past it goes to the pointer's left instead. */
  public static void show(Component owner, Object k, JComponent content, Point screen, int maxRight) {
    if (popup != null && Objects.equals(k, key)) return;
    hide();
    key = k;
    Dimension d = content.getPreferredSize();
    Rectangle sb = inWindow(owner, d);
    if (screen.x + d.width > maxRight) screen = new Point(Math.min(maxRight, screen.x - 44) - d.width, screen.y);
    int x = Math.max(sb.x + 4, Math.min(screen.x, sb.x + sb.width - d.width - 4));
    int y = Math.max(sb.y + 4, Math.min(screen.y, sb.y + sb.height - d.height - 4));
    // never under the pointer (Mark, 14 Nov 2026: near the screen's foot or side the card, pushed back on screen, came up
    // under the pointer; the board then lost the pointer, closed the card, found the pointer again and reopened it, fast)
    Point at = clear(sb, Math.min(maxRight, sb.x + sb.width - 4), d, pointer(), x, y); x = at.x; y = at.y;
    shownOwner = owner; shownContent = content; shownRight = maxRight; dodged = false;
    popup = PopupFactory.getSharedInstance().getPopup(owner, content, x, y);
    popup.show();
  }
  /** A place for a card of size d at (x, y), moved off the pointer if it would lie under it: above, left, right or below. */
  static Point clear(Rectangle sb, int right, Dimension d, Point ptr, int x, int y) {
    if (ptr == null || !new Rectangle(x - 6, y - 6, d.width + 12, d.height + 12).contains(ptr)) return new Point(x, y);
    int[][] tries = {
      { x, ptr.y - 18 - d.height },          // above the pointer
      { ptr.x - 18 - d.width, y },           // to its left
      { ptr.x + 18, y },                     // to its right
      { x, ptr.y + 18 },                     // below it
      { ptr.x - 18 - d.width, ptr.y - 18 - d.height }, { ptr.x + 18, ptr.y - 18 - d.height } };
    for (int[] t : tries) {
      int tx = Math.max(sb.x + 4, Math.min(t[0], right - d.width)), ty = Math.max(sb.y + 4, Math.min(t[1], sb.y + sb.height - d.height - 4));
      if (!new Rectangle(tx - 6, ty - 6, d.width + 12, d.height + 12).contains(ptr)) return new Point(tx, ty);
    }
    return new Point(x, y);
  }
  private static Component shownOwner; private static JComponent shownContent; private static int shownRight; private static boolean dodged;
  /** The board lost the pointer because the card came up under it (the system can move a card that would reach the Dock
   *  or the menu bar): the card is put elsewhere, once, and stays; true when so. Then the board keeps its hover rather
   *  than closing the card and opening it again and again (the flicker Mark saw, 14 Nov 2026). */
  public static boolean dodge() {
    if (popup == null || shownContent == null || !shownContent.isShowing()) return false;
    Point ptr = pointer(); if (ptr == null) return false;
    Rectangle r = new Rectangle(shownContent.getLocationOnScreen(), shownContent.getSize());
    if (!r.contains(ptr)) return false;
    if (dodged) return true;
    dodged = true;
    Rectangle sb = inWindow(shownOwner, r.getSize());
    Point at = clear(sb, Math.min(shownRight, sb.x + sb.width - 4), r.getSize(), ptr, r.x, r.y);
    popup.hide(); popup = PopupFactory.getSharedInstance().getPopup(shownOwner, shownContent, at.x, at.y); popup.show();
    return true;
  }
  /** The screen the owner is on, less the menu bar and the Dock or task bar: macOS moves a window that would reach under
   *  them, which put the card back under the pointer (the flicker Mark saw near the board's foot, 14 Nov 2026). */
  static Rectangle usable(Component owner) {
    GraphicsConfiguration gc = owner.getGraphicsConfiguration();
    if (gc == null) return new Rectangle(0, 0, 4000, 3000);
    Rectangle b = gc.getBounds();
    try { Insets i = Toolkit.getDefaultToolkit().getScreenInsets(gc); b = new Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom); } catch (RuntimeException e) { }
    return b;
  }
  /**
   * Where a card of size d may go: inside the owner's window (Mark, Issus Epic, 21 Nov 2026: "make sure the popup stays in
   * this window"), on its screen; the whole usable screen only when the window is too small to hold the card. A card
   * inside its window is drawn in that window, so it never stands over another window or program.
   */
  static Rectangle inWindow(Component owner, Dimension d) {
    Rectangle sb = usable(owner);
    Window w = owner == null ? null : (owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner));
    if (w == null || !w.isShowing()) return sb;
    Component base = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getContentPane() : w;
    if (!base.isShowing()) return sb;
    Rectangle wb = new Rectangle(base.getLocationOnScreen(), base.getSize()).intersection(sb);
    return wb.width >= d.width + 8 && wb.height >= d.height + 8 ? wb : sb;
  }
  static Point pointer() { try { PointerInfo pi = MouseInfo.getPointerInfo(); return pi == null ? null : pi.getLocation(); } catch (RuntimeException e) { return null; } }
  /** What is shown (null: nothing). */
  public static Object key() { return key; }
  public static void hide() { if (popup != null) popup.hide(); popup = null; key = null; shownContent = null; }

  static JComponent frame(JComponent inner) {
    JPanel p = new JPanel(new BorderLayout());
    p.setBackground(new Color(0xf6f0dc));
    p.setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(6, 6, 6, 6)));
    p.add(inner);
    return p;
  }
  public static JComponent card(BufferedImage im, int w) {
    int h = im.getHeight() * w / im.getWidth();
    return frame(new JLabel(SharpIcon.of(im, w, h)));   // sharp on a scaled screen
  }
  /** Large sticker(s) beside an HTML description. */
  public static JComponent piece(BufferedImage unit, BufferedImage leader, String html) {
    JPanel p = new JPanel(new BorderLayout(10, 0)); p.setOpaque(false);
    JPanel imgs = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); imgs.setOpaque(false);
    if (unit != null) imgs.add(new JLabel(new ImageIcon(unit.getScaledInstance(unit.getWidth() * 2, unit.getHeight() * 2, Image.SCALE_SMOOTH))));
    if (leader != null) imgs.add(new JLabel(new ImageIcon(leader.getScaledInstance(leader.getWidth() * 3 / 2, leader.getHeight() * 3 / 2, Image.SCALE_SMOOTH))));
    if (unit != null || leader != null) p.add(imgs, BorderLayout.WEST);
    JLabel t = new JLabel(html); t.setFont(new Font("SansSerif", Font.PLAIN, 13)); t.setVerticalAlignment(SwingConstants.TOP);
    p.add(t, BorderLayout.CENTER);
    return frame(p);
  }
}
