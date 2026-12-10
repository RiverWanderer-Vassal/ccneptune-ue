package ccnepue.ui;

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

  public static void show(Component owner, Object k, JComponent content, Point screen) {
    if (popup != null && Objects.equals(k, key)) return;
    hide();
    key = k;
    Dimension d = content.getPreferredSize();
    Rectangle sb = owner.getGraphicsConfiguration() != null ? owner.getGraphicsConfiguration().getBounds() : new Rectangle(0, 0, 4000, 3000);
    int x = Math.max(sb.x + 4, Math.min(screen.x, sb.x + sb.width - d.width - 4));
    int y = Math.max(sb.y + 4, Math.min(screen.y, sb.y + sb.height - d.height - 4));
    popup = PopupFactory.getSharedInstance().getPopup(owner, content, x, y);
    popup.show();
  }
  public static void hide() { if (popup != null) popup.hide(); popup = null; key = null; }

  static JComponent frame(JComponent inner) {
    JPanel p = new JPanel(new BorderLayout());
    p.setBackground(new Color(0xf6f0dc));
    p.setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(6, 6, 6, 6)));
    p.add(inner);
    return p;
  }
  public static JComponent card(BufferedImage im, int w) {
    int h = im.getHeight() * w / im.getWidth();
    return frame(new JLabel(new ImageIcon(im.getScaledInstance(w, h, Image.SCALE_SMOOTH))));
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
