// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.Icon;

/** Battle-log marks for rolls and draws: a green padlock (secured by both players' clients) or an amber warning (not). */
final class SecureIcon implements Icon {
  static final SecureIcon LOCK = new SecureIcon(true), WARN = new SecureIcon(false);
  final boolean lock;
  private SecureIcon(boolean lock) { this.lock = lock; }
  @Override public int getIconWidth() { return 11; }
  @Override public int getIconHeight() { return 12; }
  @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.translate(x, y);
    if (lock) {
      g.setColor(new Color(0x2a7a2a)); g.setStroke(new BasicStroke(1.6f));
      g.draw(new Arc2D.Double(2.5, 0.8, 6, 7, 0, 180, Arc2D.OPEN)); g.draw(new Line2D.Double(2.5, 4.3, 2.5, 6)); g.draw(new Line2D.Double(8.5, 4.3, 8.5, 6));
      g.fill(new RoundRectangle2D.Double(1, 5.5, 9, 6.5, 2, 2));
    } else {
      g.setColor(new Color(0xd08a00)); g.fill(new Path2D.Double() {{ moveTo(5.5, 0.5); lineTo(10.8, 11.5); lineTo(0.2, 11.5); closePath(); }});
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke(1.4f)); g.draw(new Line2D.Double(5.5, 4, 5.5, 8)); g.fill(new Ellipse2D.Double(4.8, 9.2, 1.4, 1.4));
    }
    g.dispose();
  }
}
