// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which piece a click on the board means: the topmost thing drawn at that point (core standard "A click means the piece
 * drawn there"; Mark, 2 Jan 2027, all games, from Ancients' Akragas game bf98a6: "I could never get Daphaeus to be ordered,
 * even when ... pressing directly on the leader piece. Ability to order the unit with attached leader, the unit and leader
 * individually or the leader alone is fundamental"; and 09:33 UK: "do this by which drawn layer occurs first (highest) at
 * the click point").
 *
 * The game adds every block, figure, label, counter and Leader as it paints it, one by one in the real paint order, in the
 * coordinates clicks come in (flat or tilted): never one box round a whole unit, so a gap between two blocks falls through
 * to whatever is drawn behind. A picture is added with {@link #addImage}, and only its drawn pixels count (a block's clear
 * corners, the space beside a standard's staff, round a figure); plain shapes with {@link #add}. {@link #at} walks back
 * from the last thing drawn and gives the first that is drawn at the point; where nothing is, the nearest Leader within
 * {@link #margin}; else -1, and the game falls back to the hex as before (the unit first). {@link #middle} gives a point
 * in the part of each piece that shows, and {@link #shownArea} how much of it can be pressed, for each game's check.
 */
public final class PieceHit {
  /** What a drawn piece is. Only a Leader gets the margin round him. */
  public enum Role { UNIT, LEADER, OTHER }

  /** Alpha at or above which a picture's pixel counts as drawn. */
  public static final int ALPHA = 32;

  private abstract static class Drawn {
    final int id; final Role role;
    Drawn(int id, Role role) { this.id = id; this.role = role; }
    abstract boolean contains(double x, double y);
    abstract Rectangle2D bounds();
  }
  private static final class ShapeDrawn extends Drawn {
    final Shape s; Rectangle2D b;
    ShapeDrawn(int id, Role role, Shape s) { super(id, role); this.s = s; }
    boolean contains(double x, double y) { return s.contains(x, y); }
    Rectangle2D bounds() { if (b == null) b = s.getBounds2D(); return b; }
  }
  private static final class ImageDrawn extends Drawn {
    final BufferedImage im; final AffineTransform to, back; Rectangle2D b;
    ImageDrawn(int id, Role role, BufferedImage im, AffineTransform to, AffineTransform back) { super(id, role); this.im = im; this.to = to; this.back = back; }
    boolean contains(double x, double y) {
      Point2D p = back.transform(new Point2D.Double(x, y), null);
      int px = (int) Math.floor(p.getX()), py = (int) Math.floor(p.getY());
      if (px < 0 || py < 0 || px >= im.getWidth() || py >= im.getHeight()) return false;
      return (im.getRGB(px, py) >>> 24) >= ALPHA;
    }
    Rectangle2D bounds() { if (b == null) b = to.createTransformedShape(new Rectangle2D.Double(0, 0, im.getWidth(), im.getHeight())).getBounds2D(); return b; }
  }

  private final List<Drawn> drawn = new ArrayList<>();
  /** How far outside a drawn Leader (where nothing else is drawn) a click still means him, in the click coordinates. */
  public double margin;

  /** @param margin see {@link #margin} (a game draws pieces some 40 to 80 px across: about 3 px is right). */
  public PieceHit(double margin) { this.margin = margin; }

  /** Forget the last paint (call at the start of each paint). */
  public void clear() { drawn.clear(); }

  /** One block, label, counter or Leader as a plain shape, in paint order: later ones lie over earlier ones. */
  public void add(int id, Role role, Shape outline) { if (outline != null) drawn.add(new ShapeDrawn(id, role, outline)); }

  /** As {@link #add(int, Role, Shape)}, for a rectangle. */
  public void add(int id, Role role, double x, double y, double w, double h) { add(id, role, new Rectangle2D.Double(x, y, w, h)); }

  /** A picture drawn at (x, y), w by h (the same numbers as {@code g.drawImage}): only its drawn pixels count. */
  public void addImage(int id, Role role, BufferedImage im, double x, double y, double w, double h) {
    if (im == null || w <= 0 || h <= 0) return;
    AffineTransform t = new AffineTransform(); t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
    addImage(id, role, im, t);
  }

  /** A picture drawn through {@code imageToClick} (its pixel coordinates to click coordinates: the tilt, placing and
   *  scale together): only its drawn pixels count. */
  public void addImage(int id, Role role, BufferedImage im, AffineTransform imageToClick) {
    if (im == null || imageToClick == null) return;
    try { drawn.add(new ImageDrawn(id, role, im, new AffineTransform(imageToClick), imageToClick.createInverse())); }
    catch (NoninvertibleTransformException ex) { /* drawn flat to nothing: cannot be pressed */ }
  }

  /** True when nothing has been recorded (the game uses its hex test until its first paint). */
  public boolean isEmpty() { return drawn.isEmpty(); }

  /** The pieces recorded, in the order first drawn. */
  public List<Integer> ids() { Set<Integer> s = new LinkedHashSet<>(); for (Drawn d : drawn) s.add(d.id); return new ArrayList<>(s); }

  /** The piece a click at (x, y) means: the topmost drawn there; else the nearest Leader within the margin; else -1 (the
   *  game falls back to the hex, the unit first). */
  public int at(double x, double y) {
    int top = topIndex(x, y);
    if (top >= 0) return drawn.get(top).id;
    int best = -1; double bd = margin;
    for (Drawn d : drawn) {
      if (d.role != Role.LEADER) continue;
      double dist = distance(d, x, y);
      if (dist <= bd) { bd = dist; best = d.id; }
    }
    return best;
  }

  private int topIndex(double x, double y) {
    for (int i = drawn.size() - 1; i >= 0; i--) { Drawn d = drawn.get(i); if (d.bounds().contains(x, y) && d.contains(x, y)) return i; }
    return -1;
  }
  private boolean showsAt(int id, double x, double y) { int t = topIndex(x, y); return t >= 0 && drawn.get(t).id == id; }

  private Rectangle2D boundsOf(int id) {
    Rectangle2D b = null;
    for (Drawn d : drawn) if (d.id == id) b = b == null ? (Rectangle2D) d.bounds().clone() : b.createUnion(d.bounds());
    return b;
  }

  private static final int GRID = 60;

  /** How much of a piece can be pressed (the part that shows), in square click units. */
  public double shownArea(int id) {
    Rectangle2D b = boundsOf(id); if (b == null) return 0;
    int in = 0;
    for (int i = 0; i < GRID; i++) for (int j = 0; j < GRID; j++)
      if (showsAt(id, b.getX() + b.getWidth() * (i + 0.5) / GRID, b.getY() + b.getHeight() * (j + 0.5) / GRID)) in++;
    return b.getWidth() * b.getHeight() * in / (GRID * GRID);
  }

  /** How much of a piece shows, 0 to 1 of all that is drawn of it. */
  public double shownShare(int id) {
    Rectangle2D b = boundsOf(id); if (b == null) return 0;
    int all = 0, in = 0;
    for (int i = 0; i < GRID; i++) for (int j = 0; j < GRID; j++) {
      double x = b.getX() + b.getWidth() * (i + 0.5) / GRID, y = b.getY() + b.getHeight() * (j + 0.5) / GRID;
      boolean mine = false; for (Drawn d : drawn) if (d.id == id && d.contains(x, y)) { mine = true; break; }
      if (!mine) continue;
      all++; if (showsAt(id, x, y)) in++;
    }
    return all == 0 ? 0 : (double) in / all;
  }

  /** A point well inside the part of the piece that shows (the one furthest from where it stops showing), or null when
   *  none shows: where a player would press, for the game's check. */
  public Point2D middle(int id) {
    Rectangle2D b = boundsOf(id); if (b == null) return null;
    int n = 40; Point2D best = null; double bd = -1, max = Math.max(b.getWidth(), b.getHeight());
    for (int i = 0; i <= n; i++) for (int j = 0; j <= n; j++) {
      double x = b.getX() + b.getWidth() * (i + 0.5) / (n + 1), y = b.getY() + b.getHeight() * (j + 0.5) / (n + 1);
      if (!showsAt(id, x, y)) continue;
      double d = edge(id, x, y, max);
      if (d > bd) { bd = d; best = new Point2D.Double(x, y); }
    }
    return best;
  }

  // from (x, y), where the piece shows, the distance to where it stops showing (8 directions, stepped)
  private double edge(int id, double x, double y, double max) {
    double best = max, step = Math.max(0.5, max / 80);
    for (int k = 0; k < 8; k++) {
      double t = Math.PI * 2 * k / 8, c = Math.cos(t), s = Math.sin(t), r = step;
      while (r < best && showsAt(id, x + c * r, y + s * r)) r += step;
      best = Math.min(best, r);
    }
    return best;
  }
  // the distance from (x, y) to a drawn thing (0 on it), to a tenth of the margin; beyond the margin, MAX_VALUE
  private double distance(Drawn d, double x, double y) {
    if (d.contains(x, y)) return 0;
    double step = Math.max(0.25, margin / 10);
    for (double r = step; r <= margin + 1e-9; r += step)
      for (int k = 0; k < 24; k++) { double t = Math.PI * 2 * k / 24; if (d.contains(x + r * Math.cos(t), y + r * Math.sin(t))) return r; }
    return Double.MAX_VALUE;
  }
}
