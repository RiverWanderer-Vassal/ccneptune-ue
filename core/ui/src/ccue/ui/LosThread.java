package ccue.ui;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.geom.*;
import java.util.List;

/**
 * The line of sight thread (Mark, 20 Nov 2026: "make the LoS thread work - shared with Cmd (Mac) or Ctrl (others)
 * pressed, else private - light blue, red if it is blocked, shade red the blocking hexes"; later the same day: "Mark the
 * red line with x x where los is blocked. If the origin is a fieldworks hex show a dashed red [line if] the hex at the
 * opposite end is in front of the fieldworks protection. No need for a modifier key"). In place of VASSAL's own LOS
 * thread, which does not work on the UE boards.
 *
 * Core (v0.63.0; lifted from CCN 0.1.214, CCA 0.1.111 and CCSB 0.0.12, which held identical copies): no game types here.
 * The game supplies the two ends (any hex type H), whether
 * the line is blocked and by which hexes, and whether fortifications on the first hex face the far one; this class keeps the
 * thread's state and draws it, at board scale.
 */
public final class LosThread<H> {
  /** The two ends; to is null until the drag leaves the first hex. */
  public H from, to;
  /** Cmd (Mac) or Ctrl (others) held: shown to the other players too. */
  public boolean shared;
  /** Who drew it (a thread from another player), or null for this player's own. */
  public String who;
  /** When it arrived (another player's thread fades after SHOWN_MS). */
  public long at = System.currentTimeMillis();
  public static final long SHOWN_MS = 12000;

  public LosThread(H from) { this.from = from; }
  public LosThread(H from, H to, boolean shared, String who) { this.from = from; this.to = to; this.shared = shared; this.who = who; }

  static final boolean MAC = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
  /** The share key: Cmd on a Mac (Ctrl + click is a right-click there), Ctrl elsewhere. */
  public static boolean shareDown(InputEvent e) { return MAC ? e.isMetaDown() : e.isControlDown(); }
  /** The share key's name, for the tooltip. */
  public static String shareKeyName() { return MAC ? "⌘ Cmd" : "Ctrl"; }

  static final Color CLEAR = new Color(110, 200, 255), BLOCKED = new Color(225, 35, 35);

  /**
   * Draws the thread at board scale. a, b: the hex centres (b null while it has not left its first hex); blockers: the
   * blocking hexes' outlines (shaded red); crosses: where the line is blocked (an x on the line in each blocking hex);
   * target: the far hex's outline; fortified: the first hex's fortifications face the far hex (a dashed red line);
   * label: the text at the far end; r: the hex radius.
   */
  public static void paint(Graphics2D g0, Point2D a, Point2D b, boolean blocked, List<Shape> blockers, List<Point2D> crosses, Shape origin, Shape target,
                           boolean fortified, String label, double r, float alpha) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    if (alpha < 1f) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
    Color c = blocked || fortified ? BLOCKED : CLEAR;
    if (blockers != null) for (Shape s : blockers) { g.setColor(new Color(225, 35, 35, 95)); g.fill(s); g.setColor(new Color(225, 35, 35, 200)); g.setStroke(new BasicStroke(2f)); g.draw(s); }
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(c); if (origin != null) g.draw(origin);
    if (b == null) { g.dispose(); return; }
    if (target != null) { g.setColor(c); g.draw(target); }
    Line2D line = new Line2D.Double(a, b);
    float[] dash = fortified ? new float[] { (float) (r * 0.22), (float) (r * 0.16) } : null;
    g.setColor(new Color(0, 0, 0, 130)); g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, dash, 0f)); g.draw(line);
    g.setColor(c); g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, dash, 0f)); g.draw(line);
    if (crosses != null) {   // an x on the line in each hex that blocks it
      double k = r * 0.17;
      for (Point2D p : crosses) {
        for (int pass = 0; pass < 2; pass++) {
          g.setColor(pass == 0 ? new Color(0, 0, 0, 150) : BLOCKED); g.setStroke(new BasicStroke(pass == 0 ? 6f : 3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.draw(new Line2D.Double(p.getX() - k, p.getY() - k, p.getX() + k, p.getY() + k)); g.draw(new Line2D.Double(p.getX() - k, p.getY() + k, p.getX() + k, p.getY() - k));
        }
      }
    }
    double d = r * 0.14;
    for (Point2D p : new Point2D[] { a, b }) { g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(p.getX() - d, p.getY() - d, 2 * d, 2 * d)); g.setColor(c); g.setStroke(new BasicStroke(2f)); g.draw(new Ellipse2D.Double(p.getX() - d, p.getY() - d, 2 * d, 2 * d)); }
    if (label != null && !label.isEmpty()) {
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.max(11, Math.round(r * 0.26)))); FontMetrics fm = g.getFontMetrics();
      String[] lines = label.split("\n");
      double w = 0; for (String s : lines) w = Math.max(w, fm.stringWidth(s)); w += 14;
      double lh = fm.getHeight(), h = lh * lines.length + 6;
      // beyond the far end, along the line, so the label never covers the hexes in between
      double len = Math.max(1, a.distance(b)), ux = (b.getX() - a.getX()) / len, uy = (b.getY() - a.getY()) / len;
      double cx = b.getX() + ux * (r * 0.9 + w / 2 * Math.abs(ux)), cy = b.getY() + uy * (r * 0.9 + h / 2 * Math.abs(uy));
      Rectangle cb = g.getClipBounds();   // kept inside the view (a thread to a hex at the edge)
      if (cb != null) { cx = Math.max(cb.x + w / 2 + 4, Math.min(cb.x + cb.width - w / 2 - 4, cx)); cy = Math.max(cb.y + h / 2 + 4, Math.min(cb.y + cb.height - h / 2 - 4, cy)); }
      RoundRectangle2D box = new RoundRectangle2D.Double(cx - w / 2, cy - h / 2, w, h, 9, 9);
      g.setColor(new Color(255, 255, 255, 235)); g.fill(box);
      g.setColor(c); g.setStroke(new BasicStroke(1.6f)); g.draw(box);
      for (int i = 0; i < lines.length; i++) {
        g.setColor(i == 0 ? (blocked ? BLOCKED.darker() : new Color(20, 90, 150)) : new Color(0x33, 0x33, 0x33));
        g.drawString(lines[i], (float) (cx - fm.stringWidth(lines[i]) / 2.0), (float) (cy - h / 2 + 3 + lh * i + fm.getAscent()));
      }
    }
    g.dispose();
  }

  /** The tool button's icon, drawn: an eye with a line through to a point. */
  public static void icon(Graphics2D g, Rectangle r, boolean on) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    int cx = r.x + 9, cy = r.y + r.height / 2;
    g.setStroke(new BasicStroke(1.6f)); g.setColor(new Color(0x2a1d0a));
    Path2D eye = new Path2D.Double(); eye.moveTo(cx - 6, cy); eye.quadTo(cx, cy - 7, cx + 6, cy); eye.quadTo(cx, cy + 7, cx - 6, cy); g.draw(eye);
    g.fill(new Ellipse2D.Double(cx - 2, cy - 2, 4, 4));
    g.setColor(on ? BLOCKED : new Color(30, 120, 200)); g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 3f, 3f }, 0f));
    g.drawLine(cx + 7, cy, r.x + r.width - 5, cy);
    g.fill(new Ellipse2D.Double(r.x + r.width - 8, cy - 2.5, 5, 5));
  }
}
