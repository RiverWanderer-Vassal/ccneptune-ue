package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.util.function.BooleanSupplier;
import java.util.function.ToDoubleFunction;

/**
 * The battle close-up's camera (docs/standards.md, "Combat zoom"; from CCN UE, Mark, 15 Nov 2026: "a zoom in which it
 * happens"; 17 Nov 2026: "Restore to user's prior setting after a combat zoom sequence - even on that player's own
 * turn"; 20 Nov 2026: "if a unit retreats... zoom back to the player's previous zoom and follow the retreating unit").
 * For each attack the board zooms in on the two units, holds while the fire plays, then eases back to the view the player
 * had. A retreat out of the close-up starts the zoom back as the unit begins to move, and the map then keeps the moving
 * unit in sight at the player's zoom. A wheel zoom, a drag or a zoom button meanwhile ({@link #cancel}) puts the
 * player's own view back at once.
 * <p>The board keeps its view as a zoom (1 = the whole battlefield fitted) and a pan in screen pixels, through
 * {@link View}; it draws as it always does. No game types.
 * <p><b>Vignette</b> ({@link Mode#VIGNETTE}; Mark, 22 Nov 2026: "rather than zooming the map ... perhaps a vignette of
 * the combat should appear in a circle over the battlefield - located in context on the map"; "this may apply to the game
 * as well"): the map stays at the player's own view, and the close-up is a round inset beside the battle, on the side
 * with the fewest pieces ({@link #crowd}), kept inside the map, a third of its height across, tied to the spot by a thin
 * ring round the two hexes. It grows in, stays put for the battle and fades out, with the same timing as the zoom. The
 * board draws it by calling {@link #paintVignette} after painting itself, with a {@link Scene} that paints the board at
 * a given view.
 * <p><b>Duel</b> ({@link Mode#DUEL}; Mark chose it, 22 Nov 2026, from CCA's stills): a rounded panel about half the
 * map's height and 1.9 times as wide, beside the battle on the emptier side and never over either hex, split down the
 * middle: the attacker's hex on the left, the defender's on the right, each painted large by the {@link Scene} (so the
 * two may be up to 5 hexes apart for ranged fire), with the game's names above ({@link #duelName}) and a caption below
 * ({@link #duelCaption}). On the map, rings round both hexes, a dotted line between them for fire at range 2 or more,
 * and a line from the battle to the panel. The same grow, hold and fade as the vignette. Drawn by the same
 * {@link #paintVignette} call.
 *
 * <p><b>Pair</b> ({@link Mode#PAIR}; Mark, 22 Nov 2026, on CCA's film: "the two pictures have to be separate - each one
 * proximate to its area on the map but not obscured the dice or on-map combat graphics"): two rounded panels, one per
 * combatant, each beside its own hex on that hex's emptier side, never over either hex, the other panel, or anything
 * the game names in {@link #avoid} (its dice and combat graphics). A hex off the screen has its panel at the window
 * edge nearest it, with a pointer toward it. The names go above the panels and the caption with the attacker's.
 *
 * <p><b>Span</b> ({@link Mode#SPAN}; Mark, 22 Nov 2026: "they are a contiguous whole but instead two separate shots. Make
 * them a single image!!!"): one rounded panel placed as the Duel's (close, steady, off {@link #avoid}) showing one
 * continuous view of the map, centred between the two hexes and zoomed so both hexes and about half a hex round them fill
 * it, the way the map lies (never mirrored). Its shape follows the pair: wide for neighbours side by side, nearer square
 * for diagonal ones ({@link #spanAspect}). Each name is drawn over its own unit, the caption below; same grow, hold, fade.
 */
public final class CloseUpCamera {
  /** The board's view, as the camera sees and sets it. */
  public interface View {
    double zoom(); double panX(); double panY();
    /** Sets the view and lays the board out again (no repaint: {@link CloseUpCamera} asks for one each frame). */
    void set(double zoom, double panX, double panY);
    int width(); int height();
    /** The battlefield's size and a hex's radius, in the board's own units. */
    double boardW(); double boardH(); double hexR();
    /** Called each frame, after the view is set. */
    void repaint();
  }

  public static final int IN_MS = 450, OUT_MS = 550, HOLD_MS = 1300;
  public static final double ZOOM = 2.6;

  /** How the close-up is shown: the map zoomed (the default) or a vignette over it. */
  public enum Mode { ZOOM, VIGNETTE, DUEL, PAIR, SPAN }
  /** The close-up's mode (the game's View option: "Close-up: Zoom or Vignette"). Change it only between close-ups. */
  public Mode mode = Mode.ZOOM;
  /** The board painting itself at a given view into a {@code w} x {@code h} area (the vignette's inside). */
  public interface Scene { void paint(Graphics2D g, double zoom, double panX, double panY, int w, int h); }
  /** How crowded a part of the screen is (the number of pieces drawn in it), for placing the vignette; null: all clear. */
  public ToDoubleFunction<Shape> crowd;
  /** The vignette's ring and border colour, and its fraction of the map's height across. */
  public Color ring = new Color(250, 236, 200);
  public double vignetteSize = 0.45;   // CCA 0.1.130: a third of a long Epic map's height was too small to read
  /** How many hexes across the vignette shows (at least the two units and a hex round them). */
  public double vignetteHexes = 3.5;
  Point2D va, vb;   // the two units, board units, for the vignette

  final View v;
  /** Whether the fire's own effects are still playing (the hold lasts at least until they end). */
  final BooleanSupplier busy;
  int phase;   // 0 none, 1 zooming in, 2 holding, 3 zooming out
  double[] saved, from, to; long t0, until; boolean retreat;
  final javax.swing.Timer timer;

  /** {@code busy}: the fire's effects still playing (null: never). */
  public CloseUpCamera(View v, BooleanSupplier busy) {
    this.v = v; this.busy = busy == null ? () -> false : busy;
    timer = new javax.swing.Timer(30, e -> tick());
  }

  /** Whether a close-up is under way. */
  public boolean active() { return phase != 0; }
  /** Whether it is zooming in or holding (not yet on its way back). */
  public boolean closing() { return phase == 1 || phase == 2; }
  /** Whether it is zooming in. */
  public boolean zoomingIn() { return phase == 1; }
  /**
   * The camera's clock (from CCA 0.1.125, whose game film runs each action at real time on a clock of its own): the wall
   * clock unless a game sets another. A game that drives the camera itself stops {@link #timer()} and calls {@link #tick()}.
   */
  public static java.util.function.LongSupplier clock = System::currentTimeMillis;
  /** One frame at the clock's time. */
  public void tick() { step(clock.getAsLong()); }
  /** The camera's own frame timer (every 30 ms of real time). */
  public javax.swing.Timer timer() { return timer; }
  /** Holds the close-up at least until {@code t} (more fire on the way: a battle back, First Strike). */
  public void holdUntil(long t) { if (phase != 0) until = Math.max(until, t); }
  /** Whether it is easing back to the player's view. */
  public boolean returning() { return phase == 3; }

  /**
   * Zooms in on a and b (board units), with both and a hex around them in sight; holds for the fire ({@code fireMs}) and
   * {@link #HOLD_MS}. The player's view is kept from the first close-up of a run, to go back to.
   */
  public void start(Point2D a, Point2D b, int fireMs) {
    if (v.width() <= 0 || v.height() <= 0 || a == null || b == null) return;
    if (mode != Mode.ZOOM) {   // the map stays as it is; the inset (vignette or duel panel) grows in
      long now = clock.getAsLong();
      if (phase == 0) { until = 0; placed = null; duelPlaced = null; }
      va = a; vb = b;
      if (phase == 0 || phase == 3) { t0 = now; phase = 1; }
      until = Math.max(until, now + IN_MS + fireMs + HOLD_MS); timer.start();
      return;
    }
    if (phase == 0) saved = new double[] { v.zoom(), v.panX(), v.panY() };
    double[] t = target(a, b, v.width(), v.height(), v.boardW(), v.boardH(), v.hexR());
    from = new double[] { v.zoom(), v.panX(), v.panY() }; to = t;
    t0 = clock.getAsLong(); phase = 1; until = t0 + IN_MS + fireMs + HOLD_MS;
    timer.start();
  }
  /** The close-up's view (zoom, panX, panY) on a and b: centred between them, as close as {@link #ZOOM} allows with both
   *  and a hex around them in sight. */
  static double[] target(Point2D a, Point2D b, int w, int h, double bw, double bh, double r) {
    double fit = Math.min(w / bw, h / bh);
    double mx = (a.getX() + b.getX()) / 2, my = (a.getY() + b.getY()) / 2;
    double span = Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY())) + r * 4;
    double z = Math.max(1, Math.min(4, Math.min(ZOOM, Math.min(w, h) / (fit * span))));
    double sc = fit * z, cx = (w - bw * sc) / 2, cy = (h - bh * sc) / 2;
    return new double[] { z, w / 2.0 - mx * sc - cx, h / 2.0 - my * sc - cy };
  }

  /** The vignette's view (zoom, panX, panY) for a d x d circle: sized by the circle, not by the map's fit (CCA 0.1.130:
   *  target()'s zoom, at most 4 x the fit, was too small for a wide board in a small square), showing {@code hexes} hexes
   *  across, or more when the two units and a hex round them need it, centred between them. */
  static double[] inset(Point2D a, Point2D b, int d, double bw, double bh, double r, double hexes) {
    double fit = Math.min(d / bw, d / bh);
    double span = Math.max(hexes * 2 * r, Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY())) + r * 4);
    double sc = d / span, z = Math.max(1, sc / fit);
    sc = fit * z;
    double mx = (a.getX() + b.getX()) / 2, my = (a.getY() + b.getY()) / 2, cx = (d - bw * sc) / 2, cy = (d - bh * sc) / 2;
    return new double[] { z, d / 2.0 - mx * sc - cx, d / 2.0 - my * sc - cy };
  }

  /** A unit retreats out of the close-up, its move starting at {@code moveStart}: the zoom back starts with it. */
  public void retreat(long moveStart) {
    if (closing()) { retreat = true; until = Math.min(until, moveStart - OUT_MS / 2); }
  }

  /**
   * Keeps a moving unit in sight (call each frame while it moves): when it nears the edge of the view the map moves with
   * it, eased, at the player's zoom. {@code screen} is where the unit is drawn now, in screen pixels; {@code hexPx} a hex's
   * radius on screen. Nothing while the close-up holds or is zooming, or at the whole battlefield.
   */
  public void follow(Point2D screen, double hexPx) {
    if (screen == null || phase != 0 || v.zoom() <= 1.01) return;
    double x = screen.getX(), y = screen.getY(), m = Math.max(hexPx * 2, Math.min(v.width(), v.height()) * 0.15);
    double dx = x < m ? m - x : x > v.width() - m ? v.width() - m - x : 0, dy = y < m ? m - y : y > v.height() - m ? v.height() - m - y : 0;
    if (dx == 0 && dy == 0) return;
    v.set(v.zoom(), v.panX() + dx * 0.35, v.panY() + dy * 0.35);   // a third of the way each frame
  }

  /** One frame (the camera's own timer calls it). */
  void step(long now) {
    if (mode != Mode.ZOOM && va != null) {   // the same phases, without touching the view
      if (phase == 1 && now - t0 >= IN_MS) phase = 2;
      else if (phase == 2 && now >= until && (retreat || !busy.getAsBoolean())) { t0 = now; phase = 3; retreat = false; }
      else if (phase == 3 && now - t0 >= OUT_MS) { phase = 0; va = vb = null; timer.stop(); }
      v.repaint();
      return;
    }
    if (phase == 1 || phase == 3) {
      double t = Math.min(1, (now - t0) / (double) (phase == 1 ? IN_MS : OUT_MS)), k = t * t * (3 - 2 * t);
      v.set(from[0] + (to[0] - from[0]) * k, from[1] + (to[1] - from[1]) * k, from[2] + (to[2] - from[2]) * k);
      if (t >= 1) { if (phase == 1) phase = 2; else { phase = 0; saved = null; timer.stop(); } }
    } else if (phase == 2 && now >= until && (retreat || !busy.getAsBoolean())) {
      from = new double[] { v.zoom(), v.panX(), v.panY() }; to = saved; t0 = now; phase = 3; retreat = false;
    }
    v.repaint();
  }

  /** The player zoomed or moved the map: the close-up ends and the player's own view comes back at once, so the wheel,
   *  drag or button acts on that. */
  public void cancel() {
    if (phase == 0 || mode != Mode.ZOOM && va != null) return;   // a vignette leaves the map to the player: nothing to undo
    if (saved != null) v.set(saved[0], saved[1], saved[2]);
    phase = 0; saved = null; retreat = false; timer.stop(); v.repaint();
  }

  // ------------------------------------------------------------------ the vignette

  /** How far the vignette has grown in (0 to 1), or 0 when none is showing. */
  public double vignetteShown() {
    if (mode == Mode.ZOOM || va == null || phase == 0) return 0;
    long now = clock.getAsLong();
    double t = phase == 1 ? Math.min(1, (now - t0) / (double) IN_MS) : phase == 3 ? 1 - Math.min(1, (now - t0) / (double) OUT_MS) : 1;
    return t * t * (3 - 2 * t);
  }
  /** Where a board point is drawn on screen at the board's current view. */
  Point2D toScreen(Point2D p) {
    double fit = Math.min(v.width() / v.boardW(), v.height() / v.boardH()), sc = fit * v.zoom();
    double cx = (v.width() - v.boardW() * sc) / 2, cy = (v.height() - v.boardH() * sc) / 2;
    return new Point2D.Double(p.getX() * sc + cx + v.panX(), p.getY() * sc + cy + v.panY());
  }
  /** The vignette's circle on screen for units drawn at sa and sb (hexPx a hex's radius on screen) in a w x h map:
   *  beside the battle, in the least crowded of eight directions, kept inside the map. */
  static Ellipse2D placeVignette(Point2D sa, Point2D sb, double hexPx, int w, int h, double size, ToDoubleFunction<Shape> crowd) {
    double d = Math.max(140, Math.min(w, h) * size), r = d / 2;
    double mx = (sa.getX() + sb.getX()) / 2, my = (sa.getY() + sb.getY()) / 2;
    double reach = r + Math.max(hexPx * 1.6, sa.distance(sb) / 2 + hexPx);
    Ellipse2D best = null; double bestScore = Double.MAX_VALUE;
    for (int k = 0; k < 8; k++) {
      double ang = Math.PI / 4 * k;
      double x = mx + Math.cos(ang) * reach - r, y = my + Math.sin(ang) * reach - r;
      double cx = Math.max(4, Math.min(w - d - 4, x)), cy = Math.max(4, Math.min(h - d - 4, y));
      Ellipse2D e = new Ellipse2D.Double(cx, cy, d, d);
      double moved = Math.hypot(cx - x, cy - y);   // pushed back inside the map: it may now cover the battle
      double covers = e.contains(sa) || e.contains(sb) ? 1000 : 0;
      double score = covers + moved / 4 + (crowd == null ? 0 : crowd.applyAsDouble(e) * 50) + k * 0.01;
      if (score < bestScore) { bestScore = score; best = e; }
    }
    return best;
  }
  /**
   * Draws the vignette over the board (call at the end of the board's paint, in screen pixels). {@code scene} paints the
   * board at the close-up's view inside the circle; the ring round the two hexes, the circle's shadow and border come
   * from here. Nothing when no vignette is showing.
   */
  public void paintVignette(Graphics2D g0, Scene scene) {
    if (mode == Mode.DUEL || mode == Mode.SPAN) { paintDuel(g0, scene); return; }
    if (mode == Mode.PAIR) { paintPair(g0, scene); return; }
    double k = vignetteShown();
    if (k <= 0 || scene == null) return;
    int w = v.width(), h = v.height(); if (w <= 0 || h <= 0) return;
    double fit = Math.min(w / v.boardW(), h / v.boardH()), hexPx = v.hexR() * fit * v.zoom();
    Point2D sa = toScreen(va), sb = toScreen(vb);
    Ellipse2D full = placeVignette(sa, sb, hexPx, w, h, vignetteSize, crowd);
    double d = full.getWidth() * (0.6 + 0.4 * k), cxs = full.getCenterX(), cys = full.getCenterY();
    Ellipse2D e = new Ellipse2D.Double(cxs - d / 2, cys - d / 2, d, d);
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, k)));
      // the ring round the two hexes, and a thin line to the inset
      double mx = (sa.getX() + sb.getX()) / 2, my = (sa.getY() + sb.getY()) / 2, rr = sa.distance(sb) / 2 + hexPx * 1.1;
      g.setStroke(new BasicStroke(2f));
      g.setColor(new Color(0, 0, 0, 120)); g.draw(new Ellipse2D.Double(mx - rr - 1, my - rr - 1, rr * 2 + 2, rr * 2 + 2));
      g.setColor(ring); g.draw(new Ellipse2D.Double(mx - rr, my - rr, rr * 2, rr * 2));
      double ang = Math.atan2(cys - my, cxs - mx);
      g.draw(new Line2D.Double(mx + Math.cos(ang) * rr, my + Math.sin(ang) * rr, cxs - Math.cos(ang) * d / 2, cys - Math.sin(ang) * d / 2));
      // the shadow, then the board at the close-up's view inside the circle
      g.setColor(new Color(0, 0, 0, 90)); g.fill(new Ellipse2D.Double(e.getX() + 5, e.getY() + 7, d, d));
      int id = (int) Math.round(d);
      double[] t = inset(va, vb, id, v.boardW(), v.boardH(), v.hexR(), vignetteHexes);
      Graphics2D in = (Graphics2D) g.create();
      try {
        in.clip(e); in.translate(e.getX(), e.getY());
        scene.paint(in, t[0], t[1], t[2], id, id);
      } finally { in.dispose(); }
      g.setStroke(new BasicStroke(4f)); g.setColor(new Color(40, 30, 20)); g.draw(e);
      g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(e);
    } finally { g.dispose(); }
  }

  // ------------------------------------------------------------------ the duel panel

  /** The name shown in each half of the duel panel: {@code true} the attacker's, {@code false} the defender's (null: none). */
  public java.util.function.Function<Boolean, String> duelName;
  /** The caption under the duel panel ("Close Combat", "Ranged fire, range 3"); null: none. */
  public java.util.function.Supplier<String> duelCaption;
  /** The duel panel's height as a fraction of the map's height, and its width as a multiple of its height. */
  public double duelSize = 0.5, duelAspect = 1.9;
  /** How many hexes tall each half shows (the unit's hex fills most of it). */
  public double duelHexes = 1.25;
  /** The span panel's height as a fraction of the map's height, and how far round each hex it shows, in hex radii. */
  public double spanSize = 0.42, spanMargin = 1.9;

  /** The span view's extent on the board (width, height) for units at a and b (board units, hex radius r). */
  static double[] spanBox(Point2D a, Point2D b, double r, double margin) {
    return new double[] { Math.abs(a.getX() - b.getX()) + 2 * margin * r, Math.abs(a.getY() - b.getY()) + 2 * margin * r };
  }
  /** The span panel's width over height: the shape of the two hexes and the ground round them, kept between 1 and 2.4. */
  static double spanAspect(Point2D a, Point2D b, double r, double margin) {
    double[] e = spanBox(a, b, r, margin);
    return Math.max(1.0, Math.min(2.4, e[0] / e[1]));
  }
  /** The view (zoom, panX, panY) of a w x h span panel: centred between a and b, the box round both filling it. */
  static double[] spanView(Point2D a, Point2D b, int w, int h, double bw, double bh, double r, double margin) {
    double[] e = spanBox(a, b, r, margin);
    double fit = Math.min(w / bw, h / bh), sc = Math.min(w / e[0], h / e[1]), z = Math.max(1, sc / fit);
    sc = fit * z;
    double cx = (w - bw * sc) / 2, cy = (h - bh * sc) / 2, mx = (a.getX() + b.getX()) / 2, my = (a.getY() + b.getY()) / 2;
    return new double[] { z, w / 2.0 - mx * sc - cx, h / 2.0 - my * sc - cy };
  }

  /** The duel panel on screen for units drawn at sa and sb: beside the battle and as close to it as the map allows, on the
   *  emptier side, off the game's shapes, inside the map, and never over either hex (when the map has room anywhere). */
  static Rectangle2D placeDuel(Point2D sa, Point2D sb, double hexPx, int w, int h, double size, double aspect, ToDoubleFunction<Shape> crowd) {
    return placeDuel(sa, sb, hexPx, w, h, size, aspect, crowd, null);
  }
  static Rectangle2D placeDuel(Point2D sa, Point2D sb, double hexPx, int w, int h, double size, double aspect, ToDoubleFunction<Shape> crowd,
                               java.util.List<Shape> avoid) {
    double ph = Math.max(150, h * size), pw = Math.min(w - 8, ph * aspect);
    if (pw < ph * aspect) ph = pw / aspect;
    double mx = (sa.getX() + sb.getX()) / 2, my = (sa.getY() + sb.getY()) / 2;
    Rectangle2D hexes = new Rectangle2D.Double(Math.min(sa.getX(), sb.getX()) - hexPx * 1.1, Math.min(sa.getY(), sb.getY()) - hexPx * 1.1,
        Math.abs(sa.getX() - sb.getX()) + hexPx * 2.2, Math.abs(sa.getY() - sb.getY()) + hexPx * 2.2);
    double gap = hexPx * 0.6;
    java.util.List<double[]> spots = new java.util.ArrayList<>();
    // below, above, right, left, and the four corners, snug against the two hexes
    double[][] sides = {
      { mx - pw / 2, hexes.getMaxY() + gap }, { mx - pw / 2, hexes.getMinY() - gap - ph },
      { hexes.getMaxX() + gap, my - ph / 2 }, { hexes.getMinX() - gap - pw, my - ph / 2 },
      { hexes.getMaxX() + gap, hexes.getMaxY() + gap }, { hexes.getMinX() - gap - pw, hexes.getMaxY() + gap },
      { hexes.getMaxX() + gap, hexes.getMinY() - gap - ph }, { hexes.getMinX() - gap - pw, hexes.getMinY() - gap - ph } };
    for (double[] sp : sides) spots.add(sp);
    // then 16 directions from the battle, just clear of it and a little and further out (Mark, 22 Nov 2026, on CCA's
    // film: "a little closer to the affected hexes would be good in some cases"); the same treatment as the pair's
    for (double far : new double[] { 1.0, 1.35, 1.9 })
      for (int k = 0; k < 16; k++) {
        double ang = Math.PI / 8 * k, dx = Math.cos(ang), dy = Math.sin(ang);
        double rx = hexes.getWidth() / 2 + gap + pw / 2, ry = hexes.getHeight() / 2 + gap + ph / 2;
        double t = Math.min(Math.abs(dx) < 1e-9 ? Double.MAX_VALUE : rx / Math.abs(dx), Math.abs(dy) < 1e-9 ? Double.MAX_VALUE : ry / Math.abs(dy)) * far;
        spots.add(new double[] { hexes.getCenterX() + dx * t - pw / 2, hexes.getCenterY() + dy * t - ph / 2 });
      }
    Rectangle2D best = null; double bestScore = Double.MAX_VALUE;
    for (int k = 0; k < spots.size(); k++) {
      double[] sp = spots.get(k);
      double x = Math.max(4, Math.min(w - pw - 4, sp[0])), y = Math.max(4, Math.min(h - ph - 4, sp[1]));
      Rectangle2D r = new Rectangle2D.Double(x, y, pw, ph);
      double score = duelScore(r, hexes, hexPx, crowd, avoid) + Math.hypot(x - sp[0], y - sp[1]) / 20 + k * 0.01;
      if (score < bestScore) { bestScore = score; best = r; }
    }
    return best;
  }
  static double duelScore(Rectangle2D r, Rectangle2D hexes, double hexPx, ToDoubleFunction<Shape> crowd, java.util.List<Shape> avoid) {
    double s = r.intersects(hexes) ? 1000 : 0;
    if (avoid != null) for (Shape a : avoid) if (a != null) s += avoidCost(a, r);
    if (crowd != null) s += crowd.applyAsDouble(r) * 50;
    // near the battle: the gap between the panel and the two hexes, a hex's width of it costing about a crowded patch
    double gx = Math.max(0, Math.max(hexes.getMinX() - r.getMaxX(), r.getMinX() - hexes.getMaxX()));
    double gy = Math.max(0, Math.max(hexes.getMinY() - r.getMaxY(), r.getMinY() - hexes.getMaxY()));
    return s + Math.hypot(gx, gy) / Math.max(8, hexPx) * 14;
  }

  // Where the duel panel was placed for this battle, kept as for the pair: it stays put while the dice arrive.
  Point2D duelA, duelB, duelMid; int duelW, duelH; double duelZoom; Rectangle2D duelPlaced; boolean duelCovered;
  /** The duel panel: where it was first placed for this battle (va, vb), carried with the battle if the map scrolls, unless
   *  the window or zoom changed, it would now leave the window or cover a hex, or a game's shape now covers its middle. */
  Rectangle2D steadyDuel(Point2D sa, Point2D sb, double hexPx, int w, int h, java.util.List<Shape> av) {
    return steadyDuel(sa, sb, hexPx, w, h, av, duelSize, duelAspect);
  }
  Rectangle2D steadyDuel(Point2D sa, Point2D sb, double hexPx, int w, int h, java.util.List<Shape> av, double size, double aspect) {
    Point2D mid = new Point2D.Double((sa.getX() + sb.getX()) / 2, (sa.getY() + sb.getY()) / 2);
    if (duelPlaced != null && va.equals(duelA) && vb.equals(duelB) && w == duelW && h == duelH && v.zoom() == duelZoom) {
      Rectangle2D m = new Rectangle2D.Double(duelPlaced.getX() + mid.getX() - duelMid.getX(), duelPlaced.getY() + mid.getY() - duelMid.getY(), duelPlaced.getWidth(), duelPlaced.getHeight());
      boolean ok = m.getMinX() >= 0 && m.getMinY() >= 0 && m.getMaxX() <= w && m.getMaxY() <= h;
      double rr = hexPx * 1.1;
      // a panel that had to go over a hex (no room anywhere) may stay there
      if (!duelCovered) for (Point2D p : new Point2D[] { sa, sb }) if (m.intersects(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2)) ok = false;
      if (av != null) for (Shape a : av) if (a != null && avoidCost(a, m) >= 800) ok = false;
      if (ok) return m;
    }
    Rectangle2D r = placeDuel(sa, sb, hexPx, w, h, size, aspect, crowd, av);
    duelPlaced = r; duelA = va; duelB = vb; duelMid = mid; duelW = w; duelH = h; duelZoom = v.zoom();
    double rr = hexPx * 1.1; duelCovered = false;
    for (Point2D p : new Point2D[] { sa, sb }) if (r.intersects(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2)) duelCovered = true;
    return r;
  }

  /** The view (zoom, panX, panY) for one half of the duel panel, w x h, with the unit at p in the middle. */
  static double[] half(Point2D p, int w, int h, double bw, double bh, double r, double hexes) {
    double fit = Math.min(w / bw, h / bh);
    double sc = h / (hexes * 2 * r), z = Math.max(1, sc / fit);
    sc = fit * z;
    double cx = (w - bw * sc) / 2, cy = (h - bh * sc) / 2;
    return new double[] { z, w / 2.0 - p.getX() * sc - cx, h / 2.0 - p.getY() * sc - cy };
  }

  void paintDuel(Graphics2D g0, Scene scene) {
    double k = vignetteShown();
    if (k <= 0 || scene == null) return;
    int w = v.width(), h = v.height(); if (w <= 0 || h <= 0) return;
    double fit = Math.min(w / v.boardW(), h / v.boardH()), hexPx = v.hexR() * fit * v.zoom();
    Point2D sa = toScreen(va), sb = toScreen(vb);
    java.util.List<Shape> av = null; try { av = avoid == null ? null : avoid.get(); } catch (RuntimeException e) { av = null; }
    boolean span = mode == Mode.SPAN;
    Rectangle2D full = span ? steadyDuel(sa, sb, hexPx, w, h, av, spanSize, spanAspect(va, vb, v.hexR(), spanMargin))
                            : steadyDuel(sa, sb, hexPx, w, h, av);
    double sk = 0.85 + 0.15 * k;
    double pw = full.getWidth() * sk, ph = full.getHeight() * sk;
    Rectangle2D r = new Rectangle2D.Double(full.getCenterX() - pw / 2, full.getCenterY() - ph / 2, pw, ph);
    double arc = Math.min(28, ph * 0.12);
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, k)));
      // on the map: a ring round each hex, a dotted line for fire at range, a line to the panel
      double rr = hexPx * 1.05;
      for (Point2D p : new Point2D[] { sa, sb }) {
        g.setStroke(new BasicStroke(3f)); g.setColor(new Color(0, 0, 0, 110)); g.draw(new Ellipse2D.Double(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2));
        g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(new Ellipse2D.Double(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2));
      }
      if (sa.distance(sb) > hexPx * 2.6) {
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 5f, 6f }, 0f));
        double ang = Math.atan2(sb.getY() - sa.getY(), sb.getX() - sa.getX());
        g.draw(new Line2D.Double(sa.getX() + Math.cos(ang) * rr, sa.getY() + Math.sin(ang) * rr, sb.getX() - Math.cos(ang) * rr, sb.getY() - Math.sin(ang) * rr));
      }
      double mx = (sa.getX() + sb.getX()) / 2, my = (sa.getY() + sb.getY()) / 2;
      double ex = Math.max(r.getMinX() + arc, Math.min(r.getMaxX() - arc, mx)), ey = Math.max(r.getMinY(), Math.min(r.getMaxY(), my));
      if (my < r.getMinY()) ey = r.getMinY(); else if (my > r.getMaxY()) ey = r.getMaxY();
      else { ex = mx < r.getCenterX() ? r.getMinX() : r.getMaxX(); ey = Math.max(r.getMinY() + arc, Math.min(r.getMaxY() - arc, my)); }
      g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(new Line2D.Double(mx, my, ex, ey));
      // the panel: shadow, two halves painted by the game, the divider, the frame
      RoundRectangle2D box = new RoundRectangle2D.Double(r.getX(), r.getY(), pw, ph, arc, arc);
      g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(r.getX() + 5, r.getY() + 7, pw, ph, arc, arc));
      int hw = (int) Math.round(pw / 2), hh = (int) Math.round(ph);
      double[] sv = null;
      if (span) {   // one continuous view, the way the map lies
        int iw = (int) Math.round(pw);
        sv = spanView(va, vb, iw, hh, v.boardW(), v.boardH(), v.hexR(), spanMargin);
        Graphics2D in = (Graphics2D) g.create();
        try { in.clip(box); in.translate(r.getX(), r.getY()); scene.paint(in, sv[0], sv[1], sv[2], iw, hh); } finally { in.dispose(); }
      }
      if (!span) for (int side = 0; side < 2; side++) {
        Point2D p = side == 0 ? va : vb;
        double[] t = half(p, hw, hh, v.boardW(), v.boardH(), v.hexR(), duelHexes);
        Graphics2D in = (Graphics2D) g.create();
        try {
          in.clip(box); in.clip(new Rectangle2D.Double(r.getX() + side * pw / 2, r.getY(), pw / 2, ph));
          in.translate(r.getX() + side * pw / 2, r.getY());
          scene.paint(in, t[0], t[1], t[2], hw, hh);
        } finally { in.dispose(); }
      }
      if (!span) {
        g.setColor(new Color(255, 255, 255, 170)); g.setStroke(new BasicStroke(1.5f));
        g.draw(new Line2D.Double(r.getCenterX(), r.getY() + 2, r.getCenterX(), r.getMaxY() - 2));
      }
      // the game's words: a name above each half, the caption below
      float fs = (float) Math.max(12, Math.min(20, ph / 18));
      g.setFont(g.getFont().deriveFont(Font.PLAIN, fs));
      for (int side = 0; side < 2; side++) {
        final boolean att = side == 0; String n = duelName == null ? null : safe(() -> duelName.apply(att));
        if (n == null || n.isEmpty()) continue;
        if (!span) { label(g, n, r.getX() + side * pw / 2 + pw / 4, r.getY() + fs * 0.9 + 8, pw / 2 - 16, false, w, h); continue; }
        // over its own unit: above its hex, or below it when the other unit is above (they then never share a line)
        Point2D me = att ? va : vb, them = att ? vb : va;
        double fitP = Math.min(pw / v.boardW(), ph / v.boardH()), scP = fitP * sv[0];
        double cxP = (pw - v.boardW() * scP) / 2, cyP = (ph - v.boardH() * scP) / 2;
        double ux = r.getX() + me.getX() * scP + cxP + sv[1], uy = r.getY() + me.getY() * scP + cyP + sv[2], hr = v.hexR() * scP;
        boolean below = them.getY() < me.getY() - v.hexR() * 0.5;
        double ly = below ? uy + hr + fs + 2 : uy - hr - 6;
        ly = Math.max(r.getY() + fs + 6, Math.min(r.getMaxY() - fs * 1.9 - 10, ly));
        boolean sameLine = Math.abs(va.getY() - vb.getY()) < v.hexR() * 0.5;   // side by side: each keeps to its own half
        double max = sameLine ? Math.max(80, Math.abs(va.getX() - vb.getX()) * scP - 8) : pw - 16;
        label(g, n, Math.max(r.getX() + max / 2 + 8, Math.min(r.getMaxX() - max / 2 - 8, ux)), ly, Math.min(max, pw - 16), false, w, h);
      }
      String cap = duelCaption == null ? null : safe(() -> duelCaption.get());
      if (cap != null && !cap.isEmpty()) {
        g.setFont(g.getFont().deriveFont(Font.ITALIC, fs * 1.1f));
        label(g, cap, r.getCenterX(), r.getMaxY() - fs * 0.6 - 8, pw - 32, true, w, h);
      }
      g.setStroke(new BasicStroke(4f)); g.setColor(new Color(40, 30, 20)); g.draw(box);
      g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(box);
    } finally { g.dispose(); }
  }
  static String safe(java.util.function.Supplier<String> s) { try { return s.get(); } catch (RuntimeException e) { return null; } }
  /** A line of text centred at (cx, baseline y) on a dark rounded tag, shortened with an ellipsis to fit {@code max}. */
  static void label(Graphics2D g, String text, double cx, double y, double max, boolean light) { label(g, text, cx, y, max, light, 0, 0); }
  /** The same, kept inside a w x h window (0: no limit): shortened to the window's width, and moved in from its edges
   *  (CCA 0.1.137: a name over a panel at the right edge ran off the screen). */
  static void label(Graphics2D g, String text, double cx, double y, double max, boolean light, int w, int h) {
    FontMetrics fm = g.getFontMetrics();
    int pad = 6;
    if (w > 0) max = Math.min(max, w - 8 - pad * 2);
    String t = text;
    while (t.length() > 1 && fm.stringWidth(t) > max) t = t.substring(0, t.length() - 2) + "\u2026";
    int tw = fm.stringWidth(t);
    if (w > 0) cx = Math.max(4 + pad + tw / 2.0, Math.min(w - 4 - pad - tw / 2.0, cx));
    if (h > 0) y = Math.max(4 + fm.getAscent() + 2, Math.min(h - 4 - fm.getDescent() - 2, y));
    RoundRectangle2D tag = new RoundRectangle2D.Double(cx - tw / 2.0 - pad, y - fm.getAscent() - 2, tw + pad * 2, fm.getAscent() + fm.getDescent() + 4, 8, 8);
    g.setColor(new Color(40, 30, 20, light ? 150 : 185)); g.fill(tag);
    g.setColor(new Color(250, 244, 230)); g.drawString(t, (float) (cx - tw / 2.0), (float) y);
  }

  // ------------------------------------------------------------------ the pair of panels

  /** Screen areas the pair's panels and the duel panel must stay off (the game's dice and on-map combat graphics); null: none. */
  public java.util.function.Supplier<java.util.List<Shape>> avoid;
  /** Each pair panel's height as a fraction of the map's height, its width as a multiple of its height, and how many
   *  hexes tall it shows (its unit's hex fills most of it). */
  public double pairSize = 0.34, pairAspect = 1.15, pairHexes = 1.3;

  /** Where the two pair panels go, attacker's first, for units drawn at sa and sb (screen) in a w x h map; each
   *  {@code [x, y, w, h]} plus whether its hex is off the screen. {@code tag} is the room kept above a panel for its name. */
  static Rectangle2D[] placePair(Point2D sa, Point2D sb, double hexPx, int w, int h, double pw, double ph, double tag,
                                 ToDoubleFunction<Shape> crowd, java.util.List<Shape> avoid) {
    Rectangle2D[] best = null; double bestScore = Double.MAX_VALUE;
    for (int order = 0; order < 2; order++) {   // each one first, keep the better pair
      Point2D first = order == 0 ? sa : sb, second = order == 0 ? sb : sa;
      Rectangle2D r1 = placeOne(first, sa, sb, null, hexPx, w, h, pw, ph, tag, crowd, avoid);
      Rectangle2D r2 = placeOne(second, sa, sb, r1, hexPx, w, h, pw, ph, tag, crowd, avoid);
      double score = pairScore(r1, first, sa, sb, null, hexPx, w, h, tag, crowd, avoid) + pairScore(r2, second, sa, sb, r1, hexPx, w, h, tag, crowd, avoid);
      if (score < bestScore) { bestScore = score; best = order == 0 ? new Rectangle2D[] { r1, r2 } : new Rectangle2D[] { r2, r1 }; }
    }
    return best;
  }
  static boolean offScreen(Point2D p, int w, int h) { return p.getX() < 0 || p.getY() < 0 || p.getX() > w || p.getY() > h; }
  static Rectangle2D placeOne(Point2D own, Point2D sa, Point2D sb, Rectangle2D other, double hexPx, int w, int h, double pw, double ph, double tag,
                              ToDoubleFunction<Shape> crowd, java.util.List<Shape> avoid) {
    java.util.List<double[]> spots = new java.util.ArrayList<>();
    if (!offScreen(own, w, h)) {
      double reach = hexPx * 1.25;
      // around its own hex in 16 directions, snug first, then a little and then further out (Mark, 22 Nov 2026, on
      // CCA's film: "a little closer to the affected hexes would be good in some cases")
      for (double far : new double[] { 1.0, 1.35, 1.9 })
        for (int k = 0; k < 16; k++) {
          double ang = Math.PI / 8 * k;
          double cx = own.getX() + Math.cos(ang) * (reach + pw / 2) * far, cy = own.getY() + Math.sin(ang) * (reach + ph / 2 + tag / 2) * far;
          spots.add(new double[] { cx - pw / 2, cy - ph / 2 });
        }
    } else {
      // at the window edge nearest the piece, sliding along it
      double ex = Math.max(4, Math.min(w - pw - 4, own.getX() - pw / 2)), ey = Math.max(4 + tag, Math.min(h - ph - 4, own.getY() - ph / 2));
      for (int k = -3; k <= 3; k++) {
        boolean side = own.getX() < 0 || own.getX() > w;
        spots.add(side ? new double[] { ex, ey + k * ph * 0.6 } : new double[] { ex + k * pw * 0.6, ey });
      }
    }
    Rectangle2D best = null; double bestScore = Double.MAX_VALUE;
    for (int k = 0; k < spots.size(); k++) {
      double x = Math.max(4, Math.min(w - pw - 4, spots.get(k)[0])), y = Math.max(4 + tag, Math.min(h - ph - 4, spots.get(k)[1]));
      Rectangle2D r = new Rectangle2D.Double(x, y, pw, ph);
      double score = pairScore(r, own, sa, sb, other, hexPx, w, h, tag, crowd, avoid) + Math.hypot(x - spots.get(k)[0], y - spots.get(k)[1]) / 4 + k * 0.01;
      if (score < bestScore) { bestScore = score; best = r; }
    }
    return best;
  }
  static double pairScore(Rectangle2D r, Point2D own, Point2D sa, Point2D sb, Rectangle2D other, double hexPx, int w, int h, double tag,
                          ToDoubleFunction<Shape> crowd, java.util.List<Shape> avoid) {
    Rectangle2D withTag = new Rectangle2D.Double(r.getX(), r.getY() - tag, r.getWidth(), r.getHeight() + tag);
    double s = 0, rr = hexPx * 1.1;
    for (Point2D p : new Point2D[] { sa, sb }) if (!offScreen(p, w, h) && withTag.intersects(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2)) s += 1000;
    if (other != null && withTag.intersects(other.getX() - 8, other.getY() - tag - 8, other.getWidth() + 16, other.getHeight() + tag + 16)) s += 1000;
    if (avoid != null) for (Shape a : avoid) if (a != null) s += avoidCost(a, withTag);
    if (crowd != null) s += crowd.applyAsDouble(r) * 50;
    // near its own hex: a hex's width further out costs about as much as a crowded patch
    if (!offScreen(own, w, h)) s += Math.hypot(r.getCenterX() - own.getX(), r.getCenterY() - own.getY()) / Math.max(8, hexPx) * 14;
    return s;
  }
  /** What a game's shape (dice, a volley) costs a panel: over its middle half, as much as covering it; only clipping its
   *  edge, much less and in proportion to the part covered, so a panel can sit snug against the dice. */
  static double avoidCost(Shape a, Rectangle2D panel) {
    if (!a.intersects(panel)) return 0;
    Rectangle2D mid = new Rectangle2D.Double(panel.getX() + panel.getWidth() / 4, panel.getY() + panel.getHeight() / 4, panel.getWidth() / 2, panel.getHeight() / 2);
    if (a.intersects(mid)) return 800;
    Rectangle2D o = a.getBounds2D().createIntersection(panel);
    double part = o.isEmpty() ? 0 : o.getWidth() * o.getHeight() / (panel.getWidth() * panel.getHeight());
    return 60 + 1200 * part;
  }

  void paintPair(Graphics2D g0, Scene scene) {
    double k = vignetteShown();
    if (k <= 0 || scene == null) return;
    int w = v.width(), h = v.height(); if (w <= 0 || h <= 0) return;
    double fit = Math.min(w / v.boardW(), h / v.boardH()), hexPx = v.hexR() * fit * v.zoom();
    Point2D sa = toScreen(va), sb = toScreen(vb);
    double ph = Math.max(130, h * pairSize), pw = Math.min(w / 2.0 - 12, ph * pairAspect);
    if (pw < ph * pairAspect) ph = pw / pairAspect;
    float fs = (float) Math.max(12, Math.min(18, ph / 14));
    double tag = fs + 12;
    java.util.List<Shape> av = null; try { av = avoid == null ? null : avoid.get(); } catch (RuntimeException e) { av = null; }
    Rectangle2D[] full = steadyPair(sa, sb, hexPx, w, h, pw, ph, tag, av);
    double sk = 0.85 + 0.15 * k;
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, k)));
      double rr = hexPx * 1.05;
      for (Point2D p : new Point2D[] { sa, sb }) if (!offScreen(p, w, h)) {
        g.setStroke(new BasicStroke(3f)); g.setColor(new Color(0, 0, 0, 110)); g.draw(new Ellipse2D.Double(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2));
        g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(new Ellipse2D.Double(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2));
      }
      if (sa.distance(sb) > hexPx * 2.6) {
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 5f, 6f }, 0f));
        double ang = Math.atan2(sb.getY() - sa.getY(), sb.getX() - sa.getX());
        g.draw(new Line2D.Double(sa.getX() + Math.cos(ang) * rr, sa.getY() + Math.sin(ang) * rr, sb.getX() - Math.cos(ang) * rr, sb.getY() - Math.sin(ang) * rr));
      }
      for (int side = 0; side < 2; side++) {
        Point2D own = side == 0 ? sa : sb, at = side == 0 ? va : vb;
        Rectangle2D f = full[side];
        double qw = f.getWidth() * sk, qh = f.getHeight() * sk;
        Rectangle2D r = new Rectangle2D.Double(f.getCenterX() - qw / 2, f.getCenterY() - qh / 2, qw, qh);
        double arc = Math.min(24, qh * 0.12);
        RoundRectangle2D box = new RoundRectangle2D.Double(r.getX(), r.getY(), qw, qh, arc, arc);
        // a line from its hex, or a pointer toward a hex off the screen
        double ang = Math.atan2(own.getY() - r.getCenterY(), own.getX() - r.getCenterX());
        Point2D edge = edgePoint(r, ang);
        g.setStroke(new BasicStroke(2f)); g.setColor(ring);
        if (!offScreen(own, w, h)) g.draw(new Line2D.Double(own.getX() - Math.cos(ang) * rr, own.getY() - Math.sin(ang) * rr, edge.getX(), edge.getY()));
        else {
          double tl = Math.max(12, qh * 0.09), tw2 = tl * 0.7;
          Path2D tri = new Path2D.Double();
          tri.moveTo(edge.getX() + Math.cos(ang) * tl, edge.getY() + Math.sin(ang) * tl);
          tri.lineTo(edge.getX() + Math.cos(ang + Math.PI / 2) * tw2, edge.getY() + Math.sin(ang + Math.PI / 2) * tw2);
          tri.lineTo(edge.getX() + Math.cos(ang - Math.PI / 2) * tw2, edge.getY() + Math.sin(ang - Math.PI / 2) * tw2);
          tri.closePath();
          g.setColor(new Color(40, 30, 20)); g.fill(tri); g.setColor(ring); g.draw(tri);
        }
        g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(r.getX() + 5, r.getY() + 7, qw, qh, arc, arc));
        int iw = (int) Math.round(qw), ih = (int) Math.round(qh);
        double[] t = half(at, iw, ih, v.boardW(), v.boardH(), v.hexR(), pairHexes);
        Graphics2D in = (Graphics2D) g.create();
        try { in.clip(box); in.translate(r.getX(), r.getY()); scene.paint(in, t[0], t[1], t[2], iw, ih); } finally { in.dispose(); }
        g.setStroke(new BasicStroke(4f)); g.setColor(new Color(40, 30, 20)); g.draw(box);
        g.setStroke(new BasicStroke(2f)); g.setColor(ring); g.draw(box);
        // its name above it; the caption (kind of combat, dice) with the attacker's
        g.setFont(g.getFont().deriveFont(Font.PLAIN, fs));
        final boolean att = side == 0; String n = duelName == null ? null : safe(() -> duelName.apply(att));
        if (n != null && !n.isEmpty()) label(g, n, r.getCenterX(), r.getY() - 6 - g.getFontMetrics().getDescent(), qw + 40, false, w, h);
        if (att) {
          String cap = duelCaption == null ? null : safe(() -> duelCaption.get());
          if (cap != null && !cap.isEmpty()) { g.setFont(g.getFont().deriveFont(Font.ITALIC, fs)); label(g, cap, r.getCenterX(), r.getMaxY() - fs * 0.6 - 6, qw - 16, true, w, h); }
        }
      }
    } finally { g.dispose(); }
  }
  // Where the pair was placed for this battle, so it stays put while the dice and volleys arrive (Mark, 22 Nov 2026: "once
  // a combat is on screen, leave it in place and let it update"); kept relative to each hex, so a scrolled map carries it.
  Point2D placedA, placedB, placedSa, placedSb; int placedW, placedH; double placedPw, placedPh, placedZoom; boolean placedCovered; Rectangle2D[] placed;
  /** The pair's panels: where they were first placed for this battle (va, vb), unless the window or zoom changed, a panel
   *  would now leave the window or cover a hex or the other panel, or a shape of the game's now covers a panel's middle. */
  Rectangle2D[] steadyPair(Point2D sa, Point2D sb, double hexPx, int w, int h, double pw, double ph, double tag, java.util.List<Shape> av) {
    if (placed != null && va.equals(placedA) && vb.equals(placedB) && w == placedW && h == placedH && v.zoom() == placedZoom && Math.abs(pw - placedPw) < 0.5 && Math.abs(ph - placedPh) < 0.5) {
      Rectangle2D[] moved = new Rectangle2D[2];
      boolean ok = true;
      for (int i = 0; i < 2; i++) {
        Point2D now = i == 0 ? sa : sb, then = i == 0 ? placedSa : placedSb;
        Rectangle2D r = placed[i];
        double dx = offScreen(now, w, h) ? 0 : now.getX() - then.getX(), dy = offScreen(now, w, h) ? 0 : now.getY() - then.getY();
        moved[i] = new Rectangle2D.Double(r.getX() + dx, r.getY() + dy, r.getWidth(), r.getHeight());
        Rectangle2D m = moved[i];
        if (m.getMinX() < 0 || m.getMinY() < tag || m.getMaxX() > w || m.getMaxY() > h) ok = false;
        double rr = hexPx * 1.1;
        if (!placedCovered) for (Point2D p : new Point2D[] { sa, sb }) if (!offScreen(p, w, h) && m.intersects(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2)) ok = false;
        if (av != null) for (Shape a : av) if (a != null && avoidCost(a, new Rectangle2D.Double(m.getX(), m.getY() - tag, m.getWidth(), m.getHeight() + tag)) >= 800) ok = false;
      }
      if (ok && !moved[0].intersects(moved[1])) return moved;
    }
    Rectangle2D[] full = placePair(sa, sb, hexPx, w, h, pw, ph, tag, crowd, av);
    placed = full; placedA = va; placedB = vb; placedSa = sa; placedSb = sb; placedW = w; placedH = h; placedPw = pw; placedPh = ph; placedZoom = v.zoom();
    double rr = hexPx * 1.1; placedCovered = false;
    for (Rectangle2D f : full) for (Point2D p : new Point2D[] { sa, sb }) if (!offScreen(p, w, h) && f.intersects(p.getX() - rr, p.getY() - rr, rr * 2, rr * 2)) placedCovered = true;
    return full;
  }

  /** Where a ray from the centre of r at angle ang leaves r. */
  static Point2D edgePoint(Rectangle2D r, double ang) {
    double dx = Math.cos(ang), dy = Math.sin(ang), hw = r.getWidth() / 2, hh = r.getHeight() / 2;
    double s = Math.min(dx == 0 ? Double.MAX_VALUE : hw / Math.abs(dx), dy == 0 ? Double.MAX_VALUE : hh / Math.abs(dy));
    return new Point2D.Double(r.getCenterX() + dx * s, r.getCenterY() + dy * s);
  }
}
