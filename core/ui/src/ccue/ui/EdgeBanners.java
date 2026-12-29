package ccue.ui;

import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Victory Banners along the board's edge (core standard "Victory Banners along the board's edge"; CCN UE, Mark,
 * 9-20 Nov 2026), as a display option: each side's banners won lie in the margin between its home row of hexes and the
 * table's edge, one in each notch after a hex (from the one between the first and second hexes), wrapping into the space
 * before the first hex and then into further layers, each a little left and lower; as large as the margin and the hex
 * pitch allow; the whole stack centred in the margin. A won unit or Leader shows its own block at its battlefield size
 * (the game's drawing), an objective its terrain tile with a bright banner (an hourglass while temporary), a plain win
 * the banner; grey banners mark the places still to fill where the game shows its pieces there. From CCN UE
 * ({@code BoardCanvas.paintEdgeBanners}) in core v0.134.0; the game draws its own pieces in the cells.
 */
public final class EdgeBanners {
  private EdgeBanners() { }

  /** Where one side's banners go. */
  public static final class Layout {
    public final List<Double> slots; public final int layers; public final double size, dx, dy, yc, gap;
    Layout(List<Double> slots, int layers, double size, double dx, double dy, double yc, double gap) { this.slots = slots; this.layers = layers; this.size = size; this.dx = dx; this.dy = dy; this.yc = yc; this.gap = gap; }
    /** The cell of the i-th banner. */
    public Rectangle2D cell(int i) {
      int layer = i / slots.size();
      return new Rectangle2D.Double(slots.get(i % slots.size()) - size / 2 - layer * dx, yc - size / 2 + layer * dy, size, size);
    }
    /** The centre of the i-th place. */
    public double[] centre(int i) { int layer = i / slots.size(); return new double[] { slots.get(i % slots.size()) - layer * dx, yc + layer * dy }; }
    /** The type for a unit's strength badge at this size. */
    public Font badgeFont() { return new Font("SansSerif", Font.BOLD, Math.max(10, (int) (size / 3.6))); }
  }

  /**
   * The layout, or null when there is no room (fewer than two hexes in the row, or a margin under 16 units).
   * @param apexX the centres of the side's home row of hexes, left to right
   * @param apex the line of the hexes' outer tips (or notches) on that side
   * @param edge the table's edge on that side
   * @param count the banners to place (the banners needed, or more when more are held)
   * @param R the hex's radius
   */
  public static Layout layout(List<Double> apexX, double apex, double edge, int count, double R) {
    if (apexX.size() < 2) return null;
    double gap = Math.abs(edge - apex); if (gap < 16) return null;
    boolean front = count > apexX.size();
    double half = (apexX.get(1) - apexX.get(0)) / 2;
    List<Double> slots = new ArrayList<>(); if (front) slots.add(apexX.get(0) - half);
    for (double x : apexX) slots.add(x + half);
    int layers = (count + slots.size() - 1) / slots.size();
    double pitch = apexX.get(1) - apexX.get(0);
    double sz = Math.min(Math.min(gap * 0.86 / (1 + 0.2 * (layers - 1)), pitch * 0.8), R * 0.95);
    double dx = sz * 0.36, dy = sz * 0.2;
    double yc = (edge + apex) / 2 - (layers - 1) * dy / 2;
    return new Layout(slots, layers, sz, dx, dy, yc, gap);
  }

  /** An objective's banner: its terrain tile on a faint slot, a bright banner at the lower right, and (temporary) the
   *  hourglass, as the Banner track draws it. */
  /**
   * The banner along the edge under a board point (the top of a stack first), or -1. A click there opens that side's
   * Victory Banner track ({@link BannerTrack#toggle}) and a hover says what it was won for and in which turn (standard
   * "Victory Banners along the board's edge"; from Samurai Battles 0.0.54, 29 Dec 2026).
   */
  public static int at(List<? extends Rectangle2D> rects, double x, double y) {
    for (int i = rects.size() - 1; i >= 0; i--) if (rects.get(i).contains(x, y)) return i;
    return -1;
  }
  public static void objective(Graphics2D g, BufferedImage tile, BufferedImage vb, Rectangle2D r, boolean temporary) {
    Rectangle cell = new Rectangle((int) r.getX(), (int) r.getY(), (int) r.getWidth(), (int) r.getHeight());
    Graphics2D gg = (Graphics2D) g.create();
    gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    BannerTrack.slotBack(gg, cell, null);
    if (tile != null) BannerTrack.drawFit(gg, tile, BannerTrack.shrink(cell, 0.9));
    if (vb != null) BannerTrack.drawFit(gg, vb, new Rectangle(cell.x + cell.width / 2, cell.y + cell.height / 2, cell.width / 2, cell.height / 2));
    if (temporary) BannerTrack.hourglass(gg, cell);
    gg.dispose();
  }
}
