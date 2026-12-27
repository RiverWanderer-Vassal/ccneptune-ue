package ccue.engine;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

/**
 * The one instance of each hex, found by its column and row without boxing or hashing (the Issus slowness, 22 Nov
 * 2026: every hex lookup built a {@code Long} key into a {@code HashMap}), and safe from any thread (that shared
 * {@code HashMap} was filled by {@code computeIfAbsent}, which breaks once line of sight and legality run on workers:
 * docs/standards.md, "Use every core"). Every hex of the board range is made up front, so a lookup is two array
 * reads; a hex outside the range (off-board probes) comes from a concurrent map, still one instance each.
 * The game keeps its own hex type: this only holds them.
 */
public final class HexTable<H> {
  private final int minC, minR, cols, rows;
  private final Object[] grid;
  private final BiFunction<Integer, Integer, H> make;
  private final ConcurrentHashMap<Long, H> outside = new ConcurrentHashMap<>();

  /** Hexes with {@code minC <= c <= maxC} and {@code minR <= r <= maxR} made now with {@code make(c, r)}. */
  public HexTable(int minC, int maxC, int minR, int maxR, BiFunction<Integer, Integer, H> make) {
    this.minC = minC; this.minR = minR; this.cols = maxC - minC + 1; this.rows = maxR - minR + 1;
    if (cols < 1 || rows < 1) throw new IllegalArgumentException("empty range");
    this.make = make;
    grid = new Object[cols * rows];
    for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) grid[r * cols + c] = make.apply(c + minC, r + minR);
  }

  /** The hex at column {@code c}, row {@code r}: always the same instance. */
  @SuppressWarnings("unchecked")
  public H get(int c, int r) {
    int x = c - minC, y = r - minR;
    if (x >= 0 && x < cols && y >= 0 && y < rows) return (H) grid[y * cols + x];
    return outside.computeIfAbsent(((long) c << 32) | (r & 0xffffffffL), k -> make.apply(c, r));
  }
  /** Is (c, r) in the range made up front? */
  public boolean inRange(int c, int r) { int x = c - minC, y = r - minR; return x >= 0 && x < cols && y >= 0 && y < rows; }
  /** Hexes made outside the range so far (for tests). */
  public int outside() { return outside.size(); }
}
