package ccue.ui;

import java.util.List;

/**
 * A unit with no Leader and its counters (a square marker, a round counter) stand centred in the hex together, as seen
 * (Mark, 2 Jan 2027: "the single block &amp; counter combination should be positioned centred within its hex"; Napoleonics
 * #227, 0.1.547): the blocks where they stand and the counters by them, then all of it moved so that the middle of the
 * whole as seen is the hex's middle; less far when that would put more of it over the hex's edge. With a Leader the
 * places Mark approved on 1 Jan 2027 stay. Boxes are {x0, y0, x1, y1} from the hex's centre in board units, y down; the
 * hex has its points up and down (flat sides left and right), radius r.
 */
public final class CentredPair {
  private CentredPair() {}

  /**
   * How far to move the whole group: {dx, dy}.
   * @param seen what is seen of each piece (a standing block as far back as it stands tall, its side face too)
   * @param foot what touches the board (the blocks' feet, the counters): what may not go further over the edge
   * @param r    the hex's radius (centre to a point)
   */
  public static double[] shift(List<double[]> seen, List<double[]> foot, double r) {
    double x0 = 1e18, y0 = 1e18, x1 = -1e18, y1 = -1e18;
    for (double[] b : seen) { x0 = Math.min(x0, b[0]); y0 = Math.min(y0, b[1]); x1 = Math.max(x1, b[2]); y1 = Math.max(y1, b[3]); }
    if (seen.isEmpty()) return new double[] { 0, 0 };
    double mx = -(x0 + x1) / 2, my = -(y0 + y1) / 2, was = overEdge(foot, 0, 0, r), dx = 0, dy = 0, best = Math.hypot(mx, my);
    for (int i = 0; i <= 20; i++) for (int j = 0; j <= 20; j++) {   // as near the middle as leaves no more of it over the edge
      double tx = mx * i / 20, ty = my * j / 20, off = Math.hypot(mx - tx, my - ty);
      if (off < best - 1e-9 && overEdge(foot, tx, ty, r) <= was + 1e-6) { best = off; dx = tx; dy = ty; }
    }
    return new double[] { dx, dy };
  }

  /** How far the worst corner of these boxes, moved by (dx, dy), lies over the hex's edge (0: all inside). */
  public static double overEdge(List<double[]> boxes, double dx, double dy, double r) {
    double c30 = Math.cos(Math.PI / 6), sq3 = Math.sqrt(3), over = 0;
    for (double[] b : boxes) for (int i = 0; i < 4; i++) {
      double x = Math.abs(b[i % 2 == 0 ? 0 : 2] + dx), y = Math.abs(b[i < 2 ? 1 : 3] + dy);
      over = Math.max(over, Math.max(x - r * c30, (x / sq3 + y - r) * c30));
    }
    return over;
  }
}
