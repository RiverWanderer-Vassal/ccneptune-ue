package ccue.ui;

import java.awt.*;

/**
 * The one colour of a tour's or tutorial's highlights (Mark, 22 Nov 2026: "in all places where hexes or blocks are
 * highlighted for a tour or tutorial - use medium blue to do it"; standards, "Tour and tutorial highlights are medium
 * blue"): every hex lit, and every block or hex outlined, by a scenario tour, a lesson or a tutorial step is drawn in
 * {@link #BLUE}, whatever the step is about (units, Leaders, terrain, objectives). Only a step whose colours are its
 * meaning, shown with a legend (watercourses by kind, sections by section), keeps its own colours.
 */
public final class TourHighlight {
  private TourHighlight() {}
  /** Medium blue: the same blue as an ordered unit's outline in the games. */
  public static final Color BLUE = new Color(28, 108, 220);
  /** The dark edge under an outline, so the blue reads on any terrain. */
  public static final Color EDGE = new Color(10, 20, 40, 190);
  /** The blue at alpha a (0 to 255), for a lit hex's fill. */
  public static Color fill(int a) { return new Color(BLUE.getRed(), BLUE.getGreen(), BLUE.getBlue(), a); }

  /** Lights a hex (or any shape): a light blue fill and a strong blue edge. */
  public static void light(Graphics2D g, Shape s) {
    Stroke was = g.getStroke(); Color c = g.getColor();
    g.setColor(fill(80)); g.fill(s);
    g.setColor(BLUE); g.setStroke(new BasicStroke(5f)); g.draw(s);
    g.setStroke(was); g.setColor(c);
  }
  /** Outlines a block or hex: a dark edge under a blue line, at opacity a (0 to 1; a lone item pulses). */
  public static void outline(Graphics2D g, Shape s, float a) {
    Composite was = g.getComposite(); Stroke st = g.getStroke(); Color c = g.getColor();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
    g.setColor(EDGE); g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s);
    g.setColor(BLUE); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s);
    g.setComposite(was); g.setStroke(st); g.setColor(c);
  }
}
