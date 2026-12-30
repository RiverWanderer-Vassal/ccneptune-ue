package ccue.ui;

import java.awt.image.BufferedImage;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JSplitPane;

/**
 * The scenario browser's map as large as the middle column allows (Mark, 30 Dec 2026, Ancients beside Napoleonics:
 * "CCA poor use of space to display the map as large a possible. CCN bang on. Get it? Make CCN's approach core."; from
 * Napoleonics' ScenarioBrowser.fitMapSplit, Mark 12 Dec 2026: "The battle map is the priority, for space, leaving enough
 * for the army set up and buttons").
 *
 * <p>The middle column is a vertical split: the map (with the map buttons over its right edge, {@link MapButtons}) above,
 * the two army cards and the battle's details (in a scroll pane) below. The divider gives the map the height its picture
 * needs at the column's full width (less the buttons' strip), but never so much that the army cards and three lines of
 * the details lose their room; it shows all the details' first facts (victory, historical winner, commandsandcolors.net's
 * figures) when the map can spare them while keeping nine tenths of its height (Allan, 22 Dec 2026). The split's extra
 * height goes to the map (resize weight 1).
 * <pre>
 *   JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, mapArea, lower);   // lower: sideCards NORTH, details' scroll CENTER
 *   BrowserMapFit.install(split, mapArea, () -&gt; preview.im, () -&gt; sideCards.getPreferredSize().height,
 *       () -&gt; details.getFontMetrics(details.getFont()).getHeight(), () -&gt; factLines);
 *   // and after a new battle's picture or facts: BrowserMapFit.fit(split)
 * </pre>
 */
public final class BrowserMapFit {
  private BrowserMapFit() {}
  /** The least height the map is given. */
  public static final int MIN_MAP = 160;
  /** The gap between the army cards and the details. */
  public static final int GAP = 8;

  /**
   * Where the divider goes. {@code avail} is the split's height less its divider; {@code mapW} the map area's width;
   * {@code imW}, {@code imH} the map picture's size (0 when there is none yet: the map takes what can be spared);
   * {@code cardsH} the army cards' height; {@code lineH} a details line's height; {@code factLines} how many lines the
   * details' first facts take.
   */
  public static int divider(int avail, int mapW, int imW, int imH, int cardsH, int lineH, int factLines) {
    int lowerMin = cardsH + GAP + 3 * lineH + 6, lowerAll = lowerMin + Math.max(0, factLines - 3) * lineH;
    int want = avail;
    if (imW > 0 && imH > 0) want = (int) Math.ceil((mapW - MapButtons.W - 12) * (double) imH / imW) + 6;
    int at = Math.max(MIN_MAP, Math.min(want, avail - lowerMin));
    int atAll = Math.min(want, avail - lowerAll);
    if (atAll < at && atAll >= at * 9 / 10) at = Math.max(MIN_MAP, atAll);
    return at;
  }

  private static final String KEY = "ccue.browserMapFit";
  private static final class Spec {
    final JComponent mapArea; final Supplier<BufferedImage> im; final IntSupplier cardsH, lineH, factLines;
    Spec(JComponent m, Supplier<BufferedImage> i, IntSupplier c, IntSupplier l, IntSupplier f) { mapArea = m; im = i; cardsH = c; lineH = l; factLines = f; }
  }

  /** Sets the split up (map first, resize weight 1, one-touch, slim divider) and refits it whenever it is resized. */
  public static void install(JSplitPane sp, JComponent mapArea, Supplier<BufferedImage> im, IntSupplier cardsH, IntSupplier lineH, IntSupplier factLines) {
    sp.putClientProperty(KEY, new Spec(mapArea, im, cardsH, lineH, factLines));
    sp.setResizeWeight(1.0); sp.setOneTouchExpandable(true); sp.setBorder(null); sp.setOpaque(false); sp.setDividerSize(8);
    sp.addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { fit(sp); } });
  }

  /** Refits the split (call after a new battle's picture or facts). */
  public static void fit(JSplitPane sp) {
    Object o = sp.getClientProperty(KEY);
    if (!(o instanceof Spec)) return;
    Spec s = (Spec) o;
    if (sp.getHeight() <= 0 || s.mapArea.getWidth() <= 0) return;
    BufferedImage im = s.im.get();
    int at = divider(sp.getHeight() - sp.getDividerSize(), s.mapArea.getWidth(), im == null ? 0 : im.getWidth(), im == null ? 0 : im.getHeight(),
        s.cardsH.getAsInt(), s.lineH.getAsInt(), s.factLines.getAsInt());
    if (Math.abs(sp.getDividerLocation() - at) > 2) sp.setDividerLocation(at);
  }
}
