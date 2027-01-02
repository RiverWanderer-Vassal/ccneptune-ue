// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * The scenario browser's frame, the same in every game (Mark, 2 Jan 2027, on Medieval 0.0.174 beside Ancients and
 * Napoleonics: "a somewhat different display from CCA and CCN. Is this aspect not in core yet?"). From Ancients' and
 * Napoleonics' ScenarioBrowser (the standards row "The scenario browser", Mark's 30 Dec 2026 choices):
 * <pre>
 *   +--------------------------- header -----------------------------+
 *   | search,    | heading                           | How do you     |
 *   | filters,   | map  (BrowserColumn, BrowserMapFit)| want to play?  |
 *   | the list   | armies | details | box picture    | groups (scroll)|
 *   |            | tours ............ feedback, page | Join  |        |
 *   |            |                                   | Open  | Start  |
 *   | count      |                                   | New   |        |
 *   +------------+-----------------------------------+----------------+
 * </pre>
 * The set-up column ("your game") is always on the right, {@link BrowserLook#EAST_W} wide: its groups scroll, and at its
 * foot the large Start with Join a game…, Open a file… and New scenario… stacked beside it; the Main Room line above them
 * and the Fair Play note under them. Each game supplies only the content (its filters, its groups, its buttons' actions).
 * <pre>
 *   BrowserFrame.lay(this, header, left, middle, BrowserFrame.setUpColumn(groups, start, alts, lobbyNote, fairNote));
 * </pre>
 */
public final class BrowserFrame {
  private BrowserFrame() {}
  /** The names the parts are given (for checks and for finding them again). */
  public static final String HEADER = "ccue.browser.header", LEFT = "ccue.browser.left", MIDDLE = "ccue.browser.middle",
      SETUP = "ccue.browser.setUp", GROUPS = "ccue.browser.groups", FOOT = "ccue.browser.foot", ALTS = "ccue.browser.alts";
  /** Start's least height. */
  public static final int START_H = 48;

  /**
   * Lay the browser out: header on top, the left column (search, filters, the list) full height on the left, the middle
   * column in the centre, the set-up column on the right. The browser's layout becomes a BorderLayout(10, 10), as
   * Ancients' and Napoleonics'. A null part is left out (the Guest's browse-only browser has no set-up column).
   */
  public static void lay(JPanel browser, JComponent header, JComponent left, JComponent middle, JComponent setUp) {
    browser.removeAll();
    if (!(browser.getLayout() instanceof BorderLayout)) browser.setLayout(new BorderLayout(10, 10));
    if (header != null) { header.setName(HEADER); browser.add(header, BorderLayout.NORTH); }
    if (left != null) { left.setName(LEFT); browser.add(left, BorderLayout.WEST); }
    if (middle != null) { middle.setName(MIDDLE); browser.add(middle, BorderLayout.CENTER); }
    if (setUp != null) { setUp.setName(SETUP); browser.add(setUp, BorderLayout.EAST); }
  }

  /** The groups of the set-up column, top to bottom (How do you want to play?, players, options, the game's own), 8 px apart,
   *  as wide as the column (rows wrap), in a scroll pane without a border. */
  public static JScrollPane groups(List<? extends JComponent> groups) {
    JPanel col = new Column(); col.setOpaque(false); col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
    for (JComponent g : groups) { g.setAlignmentX(0f); col.add(g); col.add(Box.createVerticalStrut(8)); }
    col.add(Box.createVerticalGlue());
    JScrollPane ms = new JScrollPane(col, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    ms.setBorder(null); ms.setOpaque(false); ms.getViewport().setOpaque(false); ms.getVerticalScrollBar().setUnitIncrement(16);
    ms.setName(GROUPS);
    return ms;
  }

  /** The groups' column. Rows that wrap (WrapLayout) work out their height from the width they had at the last layout, so
   *  when the column's width changes it lays itself out once more, then, the rows having their new widths, a second
   *  time: no row is cut (Medieval's options row lost its third line, a play tile its second, in a 390 px column). */
  static final class Column extends JPanel implements Scrollable {
    private int laidW = -1; private boolean again;
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
    public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 16; }
    public boolean getScrollableTracksViewportWidth() { return true; }
    public boolean getScrollableTracksViewportHeight() { return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height; }
    @Override public void doLayout() {
      super.doLayout();
      if (getWidth() != laidW && !again) {
        laidW = getWidth(); again = true;
        SwingUtilities.invokeLater(() -> { again = false; invalidateAll(this); revalidate(); repaint(); });
      }
    }
    static void invalidateAll(Container c) { for (Component k : c.getComponents()) { k.invalidate(); if (k instanceof Container) invalidateAll((Container) k); } c.invalidate(); }
  }

  /**
   * The set-up column: the groups (from {@link #groups}, or the game's own scroll pane) and, at the foot, Start with the
   * other ways in stacked beside it on the left (Join a game…, Open a file…, New scenario…; any null is left out), the
   * Main Room line above them and the Fair Play note under them (either may be null).
   */
  public static JPanel setUpColumn(JComponent groups, JButton start, List<? extends JButton> alts, JComponent lobbyNote, JComponent fairNote) {
    JPanel col = new JPanel(new BorderLayout(0, 8)); col.setOpaque(false);
    if (groups != null) col.add(groups, BorderLayout.CENTER);
    col.setPreferredSize(new Dimension(BrowserLook.EAST_W, 400));
    JPanel foot = new JPanel(new BorderLayout(8, 0)); foot.setOpaque(false); foot.setName(FOOT);
    List<JButton> in = new ArrayList<>(); if (alts != null) for (JButton b : alts) if (b != null) in.add(b);
    start.setFont(start.getFont().deriveFont(Font.BOLD, 16f));
    start.setPreferredSize(new Dimension(BrowserLook.EAST_W, START_H));
    if (!in.isEmpty()) {
      JPanel alt = new JPanel(new GridLayout(in.size(), 1, 0, 4)); alt.setOpaque(false); alt.setName(ALTS);
      for (JButton x : in) { x.setFont(x.getFont().deriveFont(12f)); x.setBorder(new EmptyBorder(3, 10, 3, 10)); alt.add(x); }
      foot.add(alt, BorderLayout.WEST);
      start.setPreferredSize(new Dimension(160, Math.max(START_H, alt.getPreferredSize().height)));   // Start takes the rest of the width
    }
    foot.add(start, BorderLayout.CENTER);
    if (lobbyNote != null) foot.add(lobbyNote, BorderLayout.NORTH);
    if (fairNote != null) foot.add(fairNote, BorderLayout.SOUTH);
    col.add(foot, BorderLayout.SOUTH);
    return col;
  }

  /** What is wrong with a laid-out browser's frame (empty: nothing). For checks: the set-up column on the right of the
   *  middle, the left column on its left, Start at the foot of the set-up column under its groups. */
  /**
   * Parts cut off inside {@code c}: a showing part lower than it needs (its preferred height), or running past its
   * container's edge. A scroll pane's view may be taller than its window (it scrolls), but the scroll pane must then let
   * it scroll. Mark, 2 Jan 2027: Samurai Battles' Players panel was cut off on a 1288×715 MacBook window, hiding the army
   * and level row.
   */
  static void cut(Container c, String where, List<String> out) {
    if (!c.isShowing() && c.getWidth() == 0) return;
    for (Component k : c.getComponents()) {
      if (!k.isVisible()) continue;
      if (k instanceof JScrollPane) {
        JScrollPane sp = (JScrollPane) k; Component v = sp.getViewport().getView();
        if (v != null && v.getPreferredSize().height > sp.getViewport().getHeight() + 1 && sp.getVerticalScrollBarPolicy() == ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER)
          out.add(where + ": " + label(k) + " is cut off and cannot scroll");
        if (v instanceof Container) cutInView((Container) v, where, out);
        continue;
      }
      if (k.getHeight() > 0 && k.getHeight() + 1 < k.getPreferredSize().height && !(k instanceof JViewport))
        out.add(where + ": " + label(k) + " is " + k.getHeight() + " px high, needs " + k.getPreferredSize().height);
      if (k.getY() + k.getHeight() > c.getHeight() + 1 || k.getX() + k.getWidth() > c.getWidth() + 1)
        out.add(where + ": " + label(k) + " runs past its container's edge");
      if (k instanceof Container) cut((Container) k, where, out);
    }
  }
  /** Inside a scroll pane's view the view may be tall, but its parts still get their own height. */
  private static void cutInView(Container c, String where, List<String> out) {
    for (Component k : c.getComponents()) {
      if (!k.isVisible()) continue;
      if (k instanceof JScrollPane) continue;   // a scroll pane inside: its own view scrolls
      if (k.getHeight() > 0 && k.getHeight() + 1 < k.getPreferredSize().height)
        out.add(where + ": " + label(k) + " is " + k.getHeight() + " px high, needs " + k.getPreferredSize().height);
      if (k instanceof Container) cutInView((Container) k, where, out);
    }
  }
  private static String label(Component k) {
    String n = k.getName();
    if (n != null && !n.isEmpty()) return n;
    String t = k instanceof AbstractButton ? ((AbstractButton) k).getText() : k instanceof JLabel ? ((JLabel) k).getText() : null;
    if (t != null && !t.isEmpty()) return k.getClass().getSimpleName() + " \"" + t.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim() + "\"";
    return k.getClass().getSimpleName();
  }

  /** The window sizes every game's browser check runs at: the 13" laptop benchmark and a small Mac window (Mark's
   *  MacBook, 2 Jan 2027, about 1288×715, with the Dock and menu bar). */
  public static final int[][] CHECK_SIZES = { { 1440, 875 }, { 1280, 700 } };

  /** Fonts as the Mac draws them: Lucida Grande 13 runs about 12% wider and taller than Linux's Dialog 12. Call before the
   *  browser is built, in a check only. */
  public static void macFonts() {
    for (Object k : java.util.Collections.list(UIManager.getDefaults().keys())) {
      Object v = UIManager.get(k);
      if (v instanceof javax.swing.plaf.FontUIResource) { Font f = (Font) v; UIManager.put(k, new javax.swing.plaf.FontUIResource(f.deriveFont(f.getSize2D() * 1.12f))); }
    }
  }

  /**
   * Every play mode's faults in a browser already showing in its window: presses each choice of the set-up column's first
   * group (How do you want to play?) in turn and lists {@link #faults} for each, as "mode name: fault". Call on the event
   * thread, at each of {@link #CHECK_SIZES}, once with {@link #macFonts}. Games' browser checks must call it (register
   * browserFrame.check).
   */
  public static List<String> walkModes(Container browser, JButton start) {
    List<String> out = new ArrayList<>();
    List<AbstractButton> modes = modes(browser);
    if (modes.isEmpty()) { for (String f : faults(browser, start)) out.add("browser: " + f); return out; }
    for (int i = 0; i < modes.size(); i++) {
      AbstractButton m = modes(browser).size() > i ? modes(browser).get(i) : null;
      if (m == null) { out.add("play mode " + i + " is gone after pressing another"); continue; }
      String name = label(m);
      m.doClick(0);
      Window w = SwingUtilities.getWindowAncestor(browser);
      if (w != null) w.validate(); else { browser.invalidate(); browser.validate(); }
      for (String f : faults(browser, start)) out.add(name + ": " + f);
    }
    return out;
  }
  /** The choices in the set-up column's first group. */
  static List<AbstractButton> modes(Container browser) {
    List<AbstractButton> out = new ArrayList<>();
    Component s = find(browser, SETUP);
    Component g = s instanceof Container ? find((Container) s, GROUPS) : null;
    if (!(g instanceof JScrollPane)) return out;
    Component col = ((JScrollPane) g).getViewport().getView();
    if (!(col instanceof Container) || ((Container) col).getComponentCount() == 0) return out;
    Component first = ((Container) col).getComponent(0);
    if (first instanceof Container) buttons((Container) first, out);
    return out;
  }
  private static void buttons(Container c, List<AbstractButton> out) {
    for (Component k : c.getComponents()) {
      if (k instanceof AbstractButton && k.isVisible() && k.isEnabled()) out.add((AbstractButton) k);
      else if (k instanceof Container) buttons((Container) k, out);
    }
  }

  public static List<String> faults(Container browser, JButton start) {
    List<String> out = new ArrayList<>();
    Component l = find(browser, LEFT), m = find(browser, MIDDLE), s = find(browser, SETUP);
    if (m == null) { out.add("no middle column"); return out; }
    if (l == null) out.add("no left column");
    else if (l.getX() + l.getWidth() > m.getX()) out.add("the left column is not left of the middle");
    if (s == null) { out.add("no set-up column"); return out; }
    if (s.getX() < m.getX() + m.getWidth()) out.add("the set-up column is not right of the middle");
    if (l != null && Math.abs(l.getHeight() - s.getHeight()) > 2) out.add("the left and set-up columns differ in height");
    if (s instanceof Container) cut((Container) s, "set-up column", out);   // nothing in the set-up column cut off: only a scroll pane may hold more than shows
    Component h = find(browser, HEADER);
    if (h instanceof Container) cut((Container) h, "header", out);
    if (start != null) {
      if (!SwingUtilities.isDescendingFrom(start, s)) out.add("Start is not in the set-up column");
      else {
        Rectangle r = SwingUtilities.convertRectangle(start.getParent(), start.getBounds(), s);
        if (r.y + r.height < s.getHeight() - 80) out.add("Start is not at the foot of the set-up column");
        if (r.height < START_H) out.add("Start is lower than " + START_H + " px");
      }
    }
    return out;
  }
  static Component find(Container c, String name) {
    for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; }
    return null;
  }
}
