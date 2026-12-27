package ccue.film;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The contained combat panel, a film style (Mark, 3 Dec 2026: "can we also have a style option for the popups that the
 * video uses where the combat is fully contained?"): each fight is told whole in one dark panel beside it on the
 * battlefield, as in the Dresden Epic video (MT22, 2026): the kind of attack in gold capitals and who rolls; the two
 * units by name and strength in their armies' colours, attacker → defender; the two hexes with the units on them as
 * blocks, the attack's arrow between them (gold for an attack, red for a battle back); the dice in a row under them;
 * the outcome under the dice ("3 hits"); and a stamp for what came of it (ELIMINATED, "Pajol safe"). The battlefield
 * stays as it is (no zoom); the panel sits clear of the fight and of anything kept in view.
 *
 * <p>Core draws the panel's frame, words, arrow, dice row places and stamp, and places it; the game draws what is on the
 * hexes (its own blocks, as at the table) in {@link Layout#body}. The alternative is the zoom on the map (the close-up,
 * {@link FilmStyle.Combat#ZOOM}), each game's default.
 */
public final class CombatPanel {
  private CombatPanel() { }

  public static final Color BG = new Color(0x111114), GOLD = new Color(0xf0c419), RED = new Color(0xd8352a),
      GREY = new Color(0xb4b4b4), HEX = new Color(0x8a9a52), HIT = new Color(0xf07a6a), SAFE = new Color(0x2e9a4a);
  /** The panel's size at a film 864 lines high (scaled by u): as the Dresden video's (640 × 590 at 1080). */
  public static final double W = 512, BODY_H = 300, OPEN_MS = 260, CLOSE_MS = 300;

  /** What the panel says. */
  public static final class Content {
    /** "MELEE ATTACK", "RANGED FIRE", "BATTLE BACK" (the game's words, shown in capitals). */
    public String title = "";
    /** "Mark B rolls" (or null). */
    public String roller;
    /** The units, "Austrian Line Infantry [5]", and their armies' colours (as text on the dark panel). */
    public String nameA = "", nameB = "";
    public Color colA = GOLD, colB = GOLD;
    /** A battle back (or anything the defender rolls): the frame and the arrow red. */
    public boolean back;
    /** The lines under the dice ("3 hits", "1 flag · may be ignored (support)", "Leader casualty check: passed"). */
    public List<String> lines = new ArrayList<>();
    public Color lineColour = HIT;
    /** A stamp over the defender's hex once the outcome is known ("ELIMINATED", "PAJOL SAFE"), or null. */
    public String stamp; public Color stampColour = RED;
  }

  /** Where everything goes, in the frame's pixels. */
  public static final class Layout {
    public Rectangle2D box, body, dice; public double u, lineY;
    /** The dice' size and their places across the row. */
    public double die; public final List<Point2D> diceAt = new ArrayList<>();
  }

  /** The panel's layout at scale {@code u} with its top-left at (x, y), for {@code dice} dice and {@code lines} lines. */
  public static Layout layout(double x, double y, double u, int dice, int lines) {
    Layout l = new Layout(); l.u = u;
    double w = W * u, head = 78 * u, body = BODY_H * u, die = 40 * u, row = dice > 0 ? die + 18 * u : 0, text = Math.max(1, lines) * 24 * u + 18 * u;
    l.box = new Rectangle2D.Double(x, y, w, head + body + row + text);
    l.body = new Rectangle2D.Double(x + 18 * u, y + head, w - 36 * u, body);
    l.die = die;
    double gap = 12 * u, rw = dice * die + Math.max(0, dice - 1) * gap;
    if (rw > w - 36 * u && dice > 0) { gap = 6 * u; die = Math.min(die, (w - 36 * u - (dice - 1) * gap) / dice); l.die = die; rw = dice * die + (dice - 1) * gap; }
    double dy = y + head + body + 6 * u;
    l.dice = new Rectangle2D.Double(x + (w - rw) / 2, dy, rw, die);
    for (int i = 0; i < dice; i++) l.diceAt.add(new Point2D.Double(x + (w - rw) / 2 + i * (die + gap), dy));
    l.lineY = dy + row + 4 * u;
    return l;
  }

  /** The panel's place: near the fight, clear of every rectangle to keep (the fight's units, its dice, captions) and
   *  inside the view; the nearest clear place in a ring of candidates round the fight, else the least covered. */
  public static Point2D place(double w, double h, Rectangle2D view, List<Rectangle2D> keep, Point2D fight) {
    List<Point2D> cands = new ArrayList<>();
    double pad = 0.04 * Math.min(view.getWidth(), view.getHeight());
    for (int ring = 1; ring <= 4; ring++) for (int k = 0; k < 16; k++) {
      double a = Math.PI * 2 * k / 16, d = ring * 0.22 * Math.max(w, h) + Math.max(w, h) * 0.55;
      cands.add(new Point2D.Double(fight.getX() + Math.cos(a) * d - w / 2, fight.getY() + Math.sin(a) * d - h / 2));
    }
    Point2D best = null; double bestCost = Double.MAX_VALUE;
    for (Point2D c : cands) {
      double x = Math.max(view.getX() + pad, Math.min(view.getMaxX() - w - pad, c.getX()));
      double y = Math.max(view.getY() + pad, Math.min(view.getMaxY() - h - pad, c.getY()));
      Rectangle2D r = new Rectangle2D.Double(x, y, w, h);
      double cover = 0; for (Rectangle2D k : keep) { Rectangle2D i = r.createIntersection(k); if (i.getWidth() > 0 && i.getHeight() > 0) cover += i.getWidth() * i.getHeight(); }
      double cost = cover * 1000 + fight.distance(x + w / 2, y + h / 2);
      if (cost < bestCost) { bestCost = cost; best = new Point2D.Double(x, y); }
    }
    return best;
  }

  /** How open the panel is at {@code now}: grows in over {@link #OPEN_MS} from {@code from}, fades over
   *  {@link #CLOSE_MS} after {@code until} (until &lt; 0: open). */
  public static double openness(long now, long from, long until) {
    if (now < from) return 0;
    double in = Math.min(1, (now - from) / OPEN_MS);
    double out = until < 0 || now < until ? 1 : Math.max(0, 1 - (now - until) / CLOSE_MS);
    return Math.min(1 - Math.pow(1 - in, 3), out);
  }

  /** Begins a panel's drawing: returns a Graphics with the panel's openness (its growth about its centre, its fade);
   *  the caller paints into it and disposes it. */
  public static Graphics2D open(Graphics2D g, Layout l, double open) {
    Graphics2D q = (Graphics2D) g.create();
    q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    q.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    double s = 0.86 + 0.14 * open, cx = l.box.getCenterX(), cy = l.box.getCenterY();
    q.translate(cx, cy); q.scale(s, s); q.translate(-cx, -cy);
    q.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, open))));
    return q;
  }

  /** The frame and heading: dark box, gold (red for a battle back) edge, the title, who rolls, the two names. */
  public static void frame(Graphics2D g, Layout l, Content c) {
    double u = l.u, x = l.box.getX(), y = l.box.getY(), w = l.box.getWidth();
    RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, l.box.getHeight(), 18 * u, 18 * u);
    g.setColor(new Color(0, 0, 0, 110)); g.fill(new RoundRectangle2D.Double(x + 5 * u, y + 7 * u, w, l.box.getHeight(), 18 * u, 18 * u));
    g.setColor(BG); g.fill(box);
    g.setColor(c.back ? RED : GOLD); g.setStroke(new BasicStroke((float) (3.2 * u))); g.draw(box);
    Font tf = new Font("SansSerif", Font.BOLD, (int) Math.round(22 * u));
    Font rf = new Font("SansSerif", Font.PLAIN, (int) Math.round(15 * u));
    Font nf = new Font("SansSerif", Font.BOLD, (int) Math.round(15.5 * u));
    double rollW = 0;
    if (c.roller != null && !c.roller.isEmpty()) {
      g.setFont(rf); FontMetrics fm = g.getFontMetrics(); rollW = fm.stringWidth(c.roller);
      g.setColor(GREY); g.drawString(c.roller, (float) (x + w - 16 * u - rollW), (float) (y + 27 * u));
    }
    g.setColor(c.back ? RED : GOLD);
    fitDraw(g, tf, c.title.toUpperCase(java.util.Locale.ROOT), x + 16 * u, y + 30 * u, w - 32 * u - rollW - 12 * u);
    // attacker → defender, each in its army's colour, shrunk together to fit one line
    String arrow = "  →  ";
    Font f = nf; FontMetrics fm = g.getFontMetrics(f);
    double max = w - 32 * u;
    while (fm.stringWidth(c.nameA + arrow + c.nameB) > max && f.getSize2D() > 8) { f = f.deriveFont(f.getSize2D() - 0.5f); fm = g.getFontMetrics(f); }
    g.setFont(f); float ny = (float) (y + 58 * u), nx = (float) (x + 16 * u);
    g.setColor(c.colA); g.drawString(c.nameA, nx, ny); nx += fm.stringWidth(c.nameA);
    g.setColor(Color.WHITE); g.drawString(arrow, nx, ny); nx += fm.stringWidth(arrow);
    g.setColor(c.colB); g.drawString(c.nameB, nx, ny);
  }

  /** A hex of the panel: the battlefield's green, edged in the attacker's gold or the defender's red. */
  public static void hex(Graphics2D g, Shape hex, Color edge, double u) {
    g.setColor(HEX); g.fill(hex);
    g.setColor(new Color(0, 0, 0, 60)); g.setStroke(new BasicStroke((float) (6 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(hex);
    g.setColor(edge); g.setStroke(new BasicStroke((float) (3.4 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(hex);
  }

  /** The attack's arrow, a broad solid arrow from a to b (gold for an attack, red for a battle back), grown by
   *  {@code grow} (0 to 1), with a dark edge so it reads on the hexes. Its head is one shape with its shaft. */
  public static void arrow(Graphics2D g, Point2D a, Point2D b, double width, Color c, double grow) {
    double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), len = Math.hypot(dx, dy); if (len < 1 || grow <= 0) return;
    double ux = dx / len, uy = dy / len, L = len * Math.min(1, grow), hl = width * 1.5, hw = width * 1.25, sw = width * 0.5;
    double sl = Math.max(0, L - hl);
    Path2D p = new Path2D.Double();
    p.moveTo(a.getX() - uy * sw, a.getY() + ux * sw);
    p.lineTo(a.getX() + ux * sl - uy * sw, a.getY() + uy * sl + ux * sw);
    p.lineTo(a.getX() + ux * sl - uy * hw, a.getY() + uy * sl + ux * hw);
    p.lineTo(a.getX() + ux * L, a.getY() + uy * L);
    p.lineTo(a.getX() + ux * sl + uy * hw, a.getY() + uy * sl - ux * hw);
    p.lineTo(a.getX() + ux * sl + uy * sw, a.getY() + uy * sl - ux * sw);
    p.lineTo(a.getX() + uy * sw, a.getY() - ux * sw);
    p.closePath();
    g.setColor(new Color(0, 0, 0, 150)); g.setStroke(new BasicStroke((float) (width * 0.28), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p);
    g.setColor(c); g.fill(p);
  }

  /** The lines under the dice, centred, each kept whole (shrunk to fit, never cut). */
  public static void lines(Graphics2D g, Layout l, Content c) {
    double u = l.u, y = l.lineY + 18 * u;
    for (String s : c.lines == null ? Collections.<String>emptyList() : c.lines) {
      if (s == null || s.isEmpty()) continue;
      Font f = new Font("SansSerif", Font.BOLD, (int) Math.round(16 * u)); FontMetrics fm = g.getFontMetrics(f);
      double max = l.box.getWidth() - 32 * u;
      while (fm.stringWidth(s) > max && f.getSize2D() > 8) { f = f.deriveFont(f.getSize2D() - 0.5f); fm = g.getFontMetrics(f); }
      g.setFont(f); g.setColor(c.lineColour);
      g.drawString(s, (float) (l.box.getCenterX() - fm.stringWidth(s) / 2.0), (float) y);
      y += 24 * u;
    }
  }

  /** A stamp (ELIMINATED in red, a Leader safe in green): a tilted label with a pale edge, landing (scaled down from
   *  1.6) over its first {@code age} of 0.25 s. */
  public static void stamp(Graphics2D g, String text, Color colour, double cx, double cy, double u, double age) {
    if (text == null || text.isEmpty() || age < 0) return;
    double land = Math.min(1, age / 0.25), s = 1.6 - 0.6 * (1 - Math.pow(1 - land, 2));
    Graphics2D q = (Graphics2D) g.create();
    q.translate(cx, cy); q.rotate(Math.toRadians(-8)); q.scale(s, s);
    Font f = new Font("SansSerif", Font.BOLD, (int) Math.round(20 * u)); q.setFont(f); FontMetrics fm = q.getFontMetrics();
    String t = text.toUpperCase(java.util.Locale.ROOT); double tw = fm.stringWidth(t), th = fm.getAscent();
    RoundRectangle2D r = new RoundRectangle2D.Double(-tw / 2 - 10 * u, -th / 2 - 6 * u, tw + 20 * u, th + 12 * u, 6 * u, 6 * u);
    q.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, land * 1.5) * ((AlphaComposite) g.getComposite()).getAlpha()));
    q.setColor(colour); q.fill(r);
    q.setColor(new Color(255, 245, 230)); q.setStroke(new BasicStroke((float) (2.4 * u))); q.draw(r);
    q.drawString(t, (float) (-tw / 2), (float) (th / 2 - 2 * u));
    q.dispose();
  }

  /** The transform that puts the battlefield's points {@code a} and {@code b} (board units, each with room {@code r}
   *  round it) in the middle of the panel's body, as large as fits (no larger than {@code maxScale}). */
  public static AffineTransform bodyView(Layout l, Point2D a, Point2D b, double r, double maxScale) {
    double minX = Math.min(a.getX(), b.getX()) - r, maxX = Math.max(a.getX(), b.getX()) + r;
    double minY = Math.min(a.getY(), b.getY()) - r, maxY = Math.max(a.getY(), b.getY()) + r;
    double s = Math.min(maxScale, Math.min(l.body.getWidth() / (maxX - minX), l.body.getHeight() / (maxY - minY)));
    AffineTransform t = new AffineTransform();
    t.translate(l.body.getCenterX(), l.body.getCenterY()); t.scale(s, s); t.translate(-(minX + maxX) / 2, -(minY + maxY) / 2);
    return t;
  }

  static void fitDraw(Graphics2D g, Font f, String s, double x, double y, double max) {
    FontMetrics fm = g.getFontMetrics(f);
    while (fm.stringWidth(s) > max && f.getSize2D() > 8) { f = f.deriveFont(f.getSize2D() - 0.5f); fm = g.getFontMetrics(f); }
    g.setFont(f); g.drawString(s, (float) x, (float) y);
  }
}
