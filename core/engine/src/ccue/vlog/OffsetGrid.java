package ccue.vlog;

/**
 * A legacy module's hex grid with offset rows (C&C boards): hex (column, row), both from 1, to its centre in pixels and
 * back. Odd rows start at x0, even rows at xEven; columns are dx apart, rows dy apart, row 1 at y0.
 */
public final class OffsetGrid {
  public final double x0, xEven, dx, y0, dy;
  public OffsetGrid(double x0, double xEven, double dx, double y0, double dy) { this.x0 = x0; this.xEven = xEven; this.dx = dx; this.y0 = y0; this.dy = dy; }
  public int[] pixel(int c, int r) { double x = (r % 2 == 1 ? x0 : xEven) + dx * (c - 1); return new int[] { (int) Math.round(x), (int) Math.round(y0 + dy * (r - 1)) }; }
  public int[] hex(int x, int y) { int r = (int) Math.round((y - y0) / dy) + 1; int c = (int) Math.round((x - (r % 2 == 1 ? x0 : xEven)) / dx) + 1; return new int[] { c, r }; }
}
