// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JSplitPane;

/**
 * The scenario browser's middle column, laid out the same way in every game (Mark, 30 Dec 2026, on Ancients 0.1.367's
 * tiny map with an empty band under its buttons at the MacBook's window size: "I mean CCN does this, can't you make that
 * core and use the same ?"). From Napoleonics' ScenarioBrowser: the battle's heading at the top; the map and the
 * armies' split ({@link BrowserMapFit}) taking all the height left; at the foot a tour's card (shown only during a tour)
 * over a row of the tour buttons on the left (wrapping onto more lines when narrow) with the Feedback and
 * scenario-page buttons at its right end.
 *
 * <p>Why a layout of its own: the tour buttons' row was a wrapping FlowLayout whose height was asked before its width
 * was known, so a row worked out narrow kept a two- or three-line height on a wide window, and the split, the map with
 * it, lost that height (an empty band under the buttons). Here every height is worked out in {@link #layoutContainer}
 * at the column's real width, so it can never be stale; the split is resized there and its divider fitted once its own
 * children have their sizes. Each game keeps what goes in the split's lower part (Ancients' box picture beside the details)
 * and its own right-hand set-up column (Mark, 30 Dec 2026).
 * <pre>
 *   JPanel right = new JPanel(new BrowserColumn());
 *   right.add(headRow, BrowserColumn.HEAD); right.add(split, BrowserColumn.SPLIT);
 *   right.add(tourBar, BrowserColumn.BAR); right.add(tourButtons, BrowserColumn.TOURS); right.add(pageButtons, BrowserColumn.ENDS);
 * </pre>
 * TOURS is a panel with a FlowLayout (any wrapping FlowLayout): its height is its lines at the width left of ENDS.
 */
public final class BrowserColumn implements LayoutManager2 {
  public static final String HEAD = "head", SPLIT = "split", BAR = "bar", TOURS = "tours", ENDS = "ends";
  /** Napoleonics' gaps (its nested BorderLayouts, kept to the pixel): between the heading, the split and the foot; above
   *  the buttons' row (12 under a tour's card); between the tour buttons and the page buttons. */
  public static final int GAP = 6, ROW_GAP = 6, BAR_GAP = 12, ENDS_GAP = 6;
  private final Map<String, Component> parts = new HashMap<>();

  @Override public void addLayoutComponent(Component c, Object k) {
    if (!(k instanceof String) || !(HEAD.equals(k) || SPLIT.equals(k) || BAR.equals(k) || TOURS.equals(k) || ENDS.equals(k)))
      throw new IllegalArgumentException("BrowserColumn: HEAD, SPLIT, BAR, TOURS or ENDS, not " + k);
    parts.put((String) k, c);
  }
  @Override public void addLayoutComponent(String name, Component c) { addLayoutComponent(c, name); }
  @Override public void removeLayoutComponent(Component c) { parts.values().remove(c); }
  @Override public float getLayoutAlignmentX(Container t) { return 0f; }
  @Override public float getLayoutAlignmentY(Container t) { return 0f; }
  @Override public void invalidateLayout(Container t) { }
  @Override public Dimension maximumLayoutSize(Container t) { return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE); }

  private Component on(String k) { Component c = parts.get(k); return c != null && c.isVisible() ? c : null; }

  /** The foot's height (tour's card, then the buttons' row) at the column's inner width {@code w}. */
  public int footHeight(int w) {
    Component bar = on(BAR), tours = on(TOURS), ends = on(ENDS);
    int endsW = ends == null ? 0 : ends.getPreferredSize().width, endsH = ends == null ? 0 : ends.getPreferredSize().height;
    int row = rowHeight(w, tours, ends, endsW, endsH);
    int barH = bar == null ? 0 : bar.getPreferredSize().height;
    return (bar != null ? barH + BAR_GAP : ROW_GAP) + row;
  }

  /** ENDS goes on a line of its own under TOURS when that makes the foot shorter (Samurai Battles, 30 Dec 2026: a long
   *  page button beside the tour buttons left them one per line at 1283 points, and the map lost 120 px). */
  private static boolean below(int w, Component tours, Component ends, int endsW, int endsH) {
    if (tours == null || ends == null) return false;
    int beside = Math.max(wrapHeight((Container) tours, Math.max(1, w - endsW - ENDS_GAP)), endsH);
    int under = wrapHeight((Container) tours, w) + endsH;
    return under < beside;
  }
  private static int rowHeight(int w, Component tours, Component ends, int endsW, int endsH) {
    if (below(w, tours, ends, endsW, endsH)) return wrapHeight((Container) tours, w) + endsH;
    int toursH = tours == null ? 0 : wrapHeight((Container) tours, Math.max(1, w - endsW - (ends == null ? 0 : ENDS_GAP)));
    return Math.max(toursH, endsH);
  }

  @Override public void layoutContainer(Container t) {
    synchronized (t.getTreeLock()) {
      Insets in = t.getInsets();
      int x = in.left, y = in.top, w = t.getWidth() - in.left - in.right, h = t.getHeight() - in.top - in.bottom;
      Component head = on(HEAD), split = on(SPLIT), bar = on(BAR), tours = on(TOURS), ends = on(ENDS);
      int headH = head == null ? 0 : head.getPreferredSize().height;
      int footH = footHeight(w);
      if (head != null) head.setBounds(x, y, w, headH);
      int top = y + headH + (head != null ? GAP : 0);
      int bottom = y + h - footH;
      if (split != null) {
        Rectangle was = split.getBounds();
        split.setBounds(x, top, w, Math.max(0, bottom - (footH > 0 ? GAP : 0) - top));
        // the divider is fitted once the split's own children have their sizes (also on the window's first show)
        if (split instanceof JSplitPane && !split.getBounds().equals(was)) javax.swing.SwingUtilities.invokeLater(() -> BrowserMapFit.fit((JSplitPane) split));
        if (DEBUG) debug(t, split, footH);
      }
      int fy = bottom;
      if (bar != null) { int bh = bar.getPreferredSize().height; bar.setBounds(x, fy, w, bh); fy += bh + BAR_GAP; } else fy += ROW_GAP;
      int endsW = ends == null ? 0 : ends.getPreferredSize().width, endsH = ends == null ? 0 : ends.getPreferredSize().height, rowH = y + h - fy;
      if (below(w, tours, ends, endsW, endsH)) {   // the tour buttons across the column, the page buttons at the right under them
        int th = rowH - endsH;
        tours.setBounds(x, fy, w, th);
        ends.setBounds(x + w - endsW, fy + th, endsW, endsH);
      } else {
        if (ends != null) ends.setBounds(x + w - endsW, fy, endsW, rowH);
        if (tours != null) tours.setBounds(x, fy, Math.max(0, w - endsW - (ends == null ? 0 : ENDS_GAP)), rowH);
      }
    }
  }

  @Override public Dimension preferredLayoutSize(Container t) { return size(t, true); }
  @Override public Dimension minimumLayoutSize(Container t) { return size(t, false); }
  private Dimension size(Container t, boolean pref) {
    synchronized (t.getTreeLock()) {
      Insets in = t.getInsets();
      int w = 0, h = 0;
      for (String k : new String[] { HEAD, SPLIT }) { Component c = on(k); if (c == null) continue; Dimension d = pref ? c.getPreferredSize() : c.getMinimumSize(); w = Math.max(w, d.width); h += d.height + GAP; }
      int inner = t.getWidth() > 0 ? t.getWidth() - in.left - in.right : Math.max(w, 600);
      h += footHeight(inner);
      return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
    }
  }

  /** -Dccue.browserDebug=true: each layout prints the column's and split's heights, the divider, the lower part's minimum
   *  and preferred heights and the foot's height (Ancients on the MacBook, 30 Dec 2026: an empty band no cloud run showed). */
  static final boolean DEBUG = Boolean.getBoolean("ccue.browserDebug");
  private static void debug(Container t, Component split, int footH) {
    StringBuilder b = new StringBuilder("browserDebug column ").append(t.getWidth()).append('x').append(t.getHeight())
        .append(" split ").append(split.getHeight()).append(" foot ").append(footH);
    if (split instanceof JSplitPane) {
      JSplitPane sp = (JSplitPane) split; Component low = sp.getBottomComponent();
      b.append(" divider ").append(sp.getDividerLocation());
      if (low != null) b.append(" lower min ").append(low.getMinimumSize().height).append(" pref ").append(low.getPreferredSize().height).append(" now ").append(low.getHeight());
    }
    System.err.println(b);
  }

  /** The height of {@code t}'s components laid out by its FlowLayout (wrapping onto lines) in {@code width}. */
  public static int wrapHeight(Container t, int width) {
    LayoutManager lm = t.getLayout();
    int hg = lm instanceof FlowLayout ? ((FlowLayout) lm).getHgap() : 0, vg = lm instanceof FlowLayout ? ((FlowLayout) lm).getVgap() : 0;
    Insets in = t.getInsets(); int max = width - (in.left + in.right + hg * 2);
    int h = 0, rw = 0, rh = 0; boolean any = false;
    for (Component m : t.getComponents()) {
      if (!m.isVisible()) continue;
      Dimension md = m.getPreferredSize(); any = true;
      if (rw + md.width > max && rw > 0) { h += rh + vg; rw = 0; rh = 0; }
      if (rw != 0) rw += hg;
      rw += md.width; rh = Math.max(rh, md.height);
    }
    if (!any) return 0;
    return h + rh + in.top + in.bottom + vg * 2;
  }

  /** The split in a column laid out by this, for games that want to refit it after a change of the foot (a tour starting). */
  public static JSplitPane split(Container column) {
    if (!(column.getLayout() instanceof BrowserColumn)) return null;
    Component c = ((BrowserColumn) column.getLayout()).parts.get(SPLIT);
    return c instanceof JSplitPane ? (JSplitPane) c : null;
  }
}
