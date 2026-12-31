// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.*;

/**
 * "How do you want to play?": the scenario browser's set-up column asks one question first and then shows only what that
 * answer needs (docs/standards.md, "Scenario browser: one question first"). From Ancients' browser (Mark, 20 Nov 2026: "a
 * more straightforward way to start a bot game"); made core for Napoleonics (Mark, 30 Dec 2026: "I do prefer Ancients
 * approach to selecting player and scenario configuration", then "Tiles plus box picture" on the comparison card).
 *
 * <p>Four tiles, two to a row: Against the computer, against other players, Solo, Watch. Each tile is a title over one
 * short line. It knows no game: the game passes the words ({@code text} gets {@code browser.mode.<MODE>} and
 * {@code browser.mode.<MODE>.tip}; the game maps them to its own keys) and, on a change, shows its own rows for the mode.
 * A mode the game can't offer here (no computer player in a Guest, a side taken at the table) is greyed with its reason
 * ({@link #offer}); a mode left out of {@code shown} has no tile at all.
 * <pre>
 *   PlayModes modes = new PlayModes(k -&gt; I18n.t("ui." + k), EnumSet.allOf(PlayModes.Mode.class), m -&gt; modeView(m));
 *   modes.select(PlayModes.Mode.TWO);   // no call back: the game's own state already says it
 * </pre>
 */
public final class PlayModes extends JPanel {
  /** The four ways to play, in the tiles' order. */
  public enum Mode { COMPUTER, TWO, SOLO, WATCH }

  private final Map<Mode, JToggleButton> tiles = new EnumMap<>(Mode.class);
  private final ButtonGroup group = new ButtonGroup();
  private final Consumer<Mode> onChange;
  private final Function<String, String> text;
  private Mode mode;
  private boolean quiet;
  /** The chosen tile's fill; its words are drawn in {@link #CHOSEN_TEXT}. Dark ink by default; a game may pass its own. */
  private Color chosen = new Color(0x2B, 0x22, 0x1A);
  static final Color CHOSEN_TEXT = new Color(0xFB, 0xF6, 0xE9);

  public PlayModes(Function<String, String> text, java.util.Set<Mode> shown, Consumer<Mode> onChange) {
    super(null);
    setLayout(new Grid());
    this.text = text; this.onChange = onChange;
    setOpaque(false);
    for (Mode m : Mode.values()) {
      if (!shown.contains(m)) continue;
      JToggleButton b = new Tile(label(m));
      b.setHorizontalAlignment(SwingConstants.LEFT); b.setVerticalAlignment(SwingConstants.CENTER); b.setFocusPainted(false);
      b.setName("coach.browser.mode." + m);   // lessons point at a tile by this name
      b.addActionListener(e -> { if (!quiet) change(m); });
      group.add(b); tiles.put(m, b); add(b);
    }
    setName("coach.browser.mode");
  }

  /** The tile's words: the mode's name in bold, its short line under it (wrapped, never cut). */
  String label(Mode m) {
    return "<html><b>" + esc(text.apply("browser.mode." + m)) + "</b><br><span style='font-size:90%'>" + esc(text.apply("browser.mode." + m + ".tip")) + "</span></html>";
  }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** The mode chosen (null until one is). */
  public Mode mode() { return mode; }
  /** Whether this mode has a tile. */
  public boolean shown(Mode m) { return tiles.containsKey(m); }

  /** Shows {@code m} as chosen without calling back (the game's own state already says it); null clears the choice. */
  public void select(Mode m) {
    quiet = true;
    try {
      if (m == null || !tiles.containsKey(m)) { group.clearSelection(); mode = null; }
      else { tiles.get(m).setSelected(true); mode = m; }
    } finally { quiet = false; }
  }

  /** Chooses {@code m} as if its tile were pressed (calls back), if it has a tile and is offered. */
  public void choose(Mode m) {
    JToggleButton b = tiles.get(m);
    if (b == null || !b.isEnabled()) return;
    select(m); change(m);
  }

  /** Offers a mode or greys it, with the reason on hover (null: no hover text). */
  public void offer(Mode m, boolean on, String why) {
    JToggleButton b = tiles.get(m); if (b == null) return;
    b.setEnabled(on);
    b.setToolTipText(on || why == null ? null : Tip.wrap(why));
  }
  public boolean offered(Mode m) { JToggleButton b = tiles.get(m); return b != null && b.isEnabled(); }

  /** The tile of a mode, for a lesson's pointer or a game's extra hover text. */
  public JToggleButton tile(Mode m) { return tiles.get(m); }

  /** The chosen tile's fill (the game's colour for a chosen choice, so the tiles match its other choices). */
  public void chosenColour(Color c) { if (c != null) { chosen = c; repaint(); } }

  /** A tile: drawn filled while chosen, so the answer stands out from the other three at a glance. */
  private final class Tile extends ReadableButton.Toggle {
    private Color plain;
    Tile(String t) {
      super(t);
      addItemListener(e -> look());
    }
    private void look() {
      if (plain == null) plain = getForeground();
      boolean on = isSelected() && isEnabled();
      setContentAreaFilled(!on);
      setForeground(on ? CHOSEN_TEXT : plain);
    }
    @Override public void setEnabled(boolean b) { super.setEnabled(b); look(); }
    /** The chosen tile is drawn whole here, face, edge and label: the Mac look (Aqua) paints its own pale face for a
     *  selected toggle over any fill, which left the light text unreadable (Mark, MacBook, Ancients 0.1.378, 30 Dec 2026). */
    private boolean chosenLook() { return isSelected() && isEnabled(); }
    @Override protected void paintComponent(Graphics g0) {
      if (!chosenLook()) { super.paintComponent(g0); return; }
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int arc = Math.min(12, getHeight() - 2);
        g.setColor(chosen); g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
        g.setColor(chosen.darker()); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
        ReadableButton.label(this, g, CHOSEN_TEXT);
      } finally { g.dispose(); }
    }
    @Override protected void paintBorder(Graphics g) { if (!chosenLook()) super.paintBorder(g); }
  }

  /** Two tiles to a row, each row as tall as its longer tile needs at the column's real width, so a title or line that wraps
   *  (a long word in German, a larger text size, a narrow column) grows its row and is never cut (Mark, 31 Dec 2026, MacBook:
   *  "Against the computer" took two lines and its line under it lost its last words). The height asked for follows the
   *  panel's width; when the width changes the panel asks to be laid out again. */
  private final class Grid implements LayoutManager {
    static final int GAP = 6;
    private int asked = -1;
    @Override public void addLayoutComponent(String n, Component c) { }
    @Override public void removeLayoutComponent(Component c) { }
    @Override public Dimension minimumLayoutSize(Container p) { return preferredLayoutSize(p); }
    @Override public Dimension preferredLayoutSize(Container p) {
      Insets in = p.getInsets();
      int natural = 0; for (Component c : p.getComponents()) natural = Math.max(natural, c.getPreferredSize().width);
      int w = width(p);
      int colW = w > 0 ? col(p, w) : natural;
      int h = 0; int[] rows = rows(p, colW);
      for (int r : rows) h += r;
      h += Math.max(0, rows.length - 1) * GAP + in.top + in.bottom;
      asked = w;
      return new Dimension(w > 0 ? w : 2 * natural + GAP + in.left + in.right, h);
    }
    @Override public void layoutContainer(Container p) {
      Insets in = p.getInsets();
      int w = p.getWidth(), colW = col(p, w);
      int[] rows = rows(p, colW);
      int y = in.top; Component[] cs = p.getComponents();
      for (int i = 0, r = 0; i < cs.length; i += 2, r++) {
        cs[i].setBounds(in.left, y, colW, rows[r]);
        if (i + 1 < cs.length) cs[i + 1].setBounds(in.left + colW + GAP, y, w - in.left - in.right - colW - GAP, rows[r]);
        y += rows[r] + GAP;
      }
      int need = y - GAP + in.bottom;
      if (w != asked || (need != p.getHeight() && w > 0)) { asked = w; SwingUtilities.invokeLater(p::revalidate); }
    }
    /** The width to fit: the panel's own once laid out, else its parent's (less the parent's insets). */
    private int width(Container p) {
      if (p.getWidth() > 0) return p.getWidth();
      Container up = p.getParent();
      if (up == null || up.getWidth() <= 0) return 0;
      Insets ui = up.getInsets(); return up.getWidth() - ui.left - ui.right;
    }
    private int col(Container p, int w) { Insets in = p.getInsets(); return Math.max(1, (w - in.left - in.right - GAP) / 2); }
    private int[] rows(Container p, int colW) {
      Component[] cs = p.getComponents();
      int[] rows = new int[(cs.length + 1) / 2];
      for (int i = 0; i < cs.length; i++) rows[i / 2] = Math.max(rows[i / 2], tall(cs[i], colW));
      return rows;
    }
  }

  /** How tall a tile must be to show its words whole at width {@code w}. */
  static int tall(Component c, int w) {
    int h = c.getPreferredSize().height;
    if (c instanceof AbstractButton) {
      AbstractButton b = (AbstractButton) c;
      Object v = b.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
      if (v instanceof javax.swing.text.View) {
        Insets in = b.getInsets();
        javax.swing.text.View view = (javax.swing.text.View) v;
        float textW = Math.max(1, w - in.left - in.right);
        view.setSize(textW, 0);
        h = Math.max(h, (int) Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + in.top + in.bottom);
      }
    }
    return h;
  }

  private void change(Mode m) { mode = m; if (onChange != null) onChange.accept(m); }
}
