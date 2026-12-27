package ccue.ui;

import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * Figures that walk (Mark, 3 Dec 2026: "in my CCN epic video ... the figure's legs appear to move when the figures
 * move/retreat ... can we have that effect for figures mode / retreats of figures ... standard core feature"). A figure
 * is one still picture, so the stride is drawn: the picture is cut at the hip; the legs below swing forward and back
 * about the hip line (a shear, nothing above the hip moves with them) while the whole figure rises a little at each
 * step, as the Dresden video's miniatures marched and galloped with a bob. Horses rock on the gallop; guns jolt on
 * their wheels.
 *
 * <p>The stride follows the ground covered, never the clock: one full stride (two steps, or one gallop) per hex, so
 * feet never slide and a figure that stops stops striding ({@code travelled} is the eased distance along the move's
 * route, in hexes, as the game draws it). It ramps in over the first quarter hex and out over the last, so a figure
 * sets off and halts standing straight. The figure keeps its true size and its feet stay on its block's place
 * (core standard "Pieces at true size"): the stride only shears and lifts, never scales.
 */
public final class Stride {
  private Stride() { }

  /** How a figure goes: on foot (infantry, Leaders on foot), on horseback (cavalry, mounted Leaders, horse artillery's
   *  riders), or on wheels (foot artillery's guns: no legs, a jolt). */
  public enum Gait {
    FOOT(0.40, 0.20, 0.022, 0.0),
    HORSE(0.42, 0.16, 0.030, 2.2),
    WHEELS(0.0, 0.0, 0.012, 0.6);
    /** Share of the picture's height below the hip; the legs' greatest swing (shear: x moved per y below the hip); the
     *  bob (share of the height); the rock (degrees, about the feet). */
    public final double legs, swing, bob, rock;
    Gait(double legs, double swing, double bob, double rock) { this.legs = legs; this.swing = swing; this.bob = bob; this.rock = rock; }
  }

  /** Strides per hex: one full stride (left and right foot, or one gallop) for each hex crossed. */
  public static double perHex = 1.0;
  /** Off: figures glide as before (an animation option a game may tie to its own). */
  public static volatile boolean on = true;

  /** How far into its stride (0 standing) a figure is, for a move of {@code hexes} with {@code travelled} covered. */
  public static double amplitude(double travelled, double hexes) {
    if (hexes <= 0) return 0;
    double in = Math.min(1, travelled / 0.25), out = Math.min(1, (hexes - travelled) / 0.25);
    return Math.max(0, Math.min(in, out));
  }

  /**
   * Draws {@code im} in the box (x, y, w, h), striding. {@code travelled}: hexes covered so far along the route (eased
   * as the piece is drawn); {@code hexes}: the route's length; {@code offset}: this figure's phase in strides (0 for
   * soldiers in step; riders a little apart). Falls back to a plain draw when the figure is not moving.
   */
  public static void draw(Graphics2D g, BufferedImage im, double x, double y, double w, double h, Gait gait,
                          double travelled, double hexes, double offset) {
    double amp = on ? amplitude(travelled, hexes) : 0;
    if (im == null) return;
    if (amp <= 0 || gait == null) { plain(g, im, x, y, w, h); return; }
    double ph = 2 * Math.PI * (travelled * perHex + offset);
    // the body rises at each footfall (twice a stride), highest mid-step
    double lift = -gait.bob * h * amp * Math.abs(Math.sin(ph));
    double rock = Math.toRadians(gait.rock) * amp * Math.sin(ph);
    Graphics2D q = (Graphics2D) g.create();
    try {
      q.translate(0, lift);
      if (rock != 0) q.rotate(rock, x + w / 2, y + h);   // about the feet
      if (gait.legs <= 0) { plain(q, im, x, y, w, h); return; }
      double hip = y + h * (1 - gait.legs);
      Shape clip0 = q.getClip();
      // above the hip: as drawn (a hair of overlap so no seam opens at the cut)
      q.clip(new Rectangle2D.Double(x - w, y - h, w * 3, hip - y + h + 0.6));
      plain(q, im, x, y, w, h);
      q.setClip(clip0);
      // below it: the legs swing about the hip line; the feet go forward and back by swing × leg length
      q.clip(new Rectangle2D.Double(x - w, hip, w * 3, h * 2));
      double k = gait.swing * amp * Math.sin(ph);
      AffineTransform sh = new AffineTransform(1, 0, k, 1, -k * hip, 0);   // x' = x + k (y - hip)
      q.transform(sh);
      plain(q, im, x, y, w, h);
    } finally { q.dispose(); }
  }

  /** The picture at a position and size given to the sub-pixel. */
  public static void plain(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    AffineTransform at = new AffineTransform(); at.translate(x, y); at.scale(w / im.getWidth(), h / im.getHeight());
    g.drawImage(im, at, null);
  }

  /** The eased distance covered along a route of {@code hexes} after {@code t} hex-times, as games ease each hex
   *  (smoothstep), so the stride matches where the figure is drawn. */
  public static double travelled(double t, int hexes) {
    if (t <= 0) return 0;
    if (t >= hexes) return hexes;
    int i = (int) t; double f = t - i; return i + f * f * (3 - 2 * f);
  }
}
