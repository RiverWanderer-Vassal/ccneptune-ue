package ccue.ui;

import java.awt.*;
import java.awt.geom.Path2D;
import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.plaf.basic.BasicTreeUI;

/**
 * A drill-down triangle for a list tree, set on that tree's own UI, never the look and feel (from CCN UE's scenario
 * chooser; cc-ue-core docs/seeding.md, audit of 16 Nov 2026). The game supplies the colour.
 */
public final class Twisty implements Icon {
  final boolean open; final Color colour;
  public Twisty(boolean open, Color colour) { this.open = open; this.colour = colour; }
  public int getIconWidth() { return 14; }
  public int getIconHeight() { return 14; }
  public void paintIcon(Component c, Graphics g0, int x, int y) {
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(colour); g.translate(x, y);
    Path2D.Double p = new Path2D.Double();
    if (open) { p.moveTo(2, 4); p.lineTo(12, 4); p.lineTo(7, 10.5); } else { p.moveTo(4, 2); p.lineTo(10.5, 7); p.lineTo(4, 12); }
    p.closePath(); g.fill(p); g.dispose();
  }
  /** Sets the triangles on a tree; call from the tree's {@code updateUI()} after {@code super.updateUI()} so they survive a
   *  look-and-feel change. */
  public static void on(JTree tree, Color colour) {
    if (tree.getUI() instanceof BasicTreeUI) { BasicTreeUI ui = (BasicTreeUI) tree.getUI(); ui.setCollapsedIcon(new Twisty(false, colour)); ui.setExpandedIcon(new Twisty(true, colour)); }
  }
}
