package ccue.ui;

import java.awt.*;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.tree.*;

/**
 * The scenario browser's look (core standard "The scenario browser", Layout: "One palette and flat controls on every
 * platform (segments, flat buttons, rounded groups)"), as CCN UE's and CCA UE's: the cream-and-ink palette, flat rounded
 * buttons, segments, rounded panels, titled groups for the "your game" column, a wrapping row layout, and the list's
 * row renderer (the code small, the name, the year at the right; group headings in small capitals with their counts; a
 * community scenario marked ✎, one not yet rules-complete grey and ⚠). Lifted from CCA UE's ScenarioBrowser (0.1.154 on)
 * in core v0.58.0, so a new module's browser starts in the same look. No game types.
 */
public final class BrowserLook {
  static String esc(String t) { return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  private BrowserLook() { }
  public static final Color INK = new Color(0x2b2418), CREAM = new Color(0xf6f0dc), PAPER = new Color(0xf8f3e4), LINE = new Color(0xc9b88f),
      BROWN = new Color(0x6b5a37), FIELD = new Color(0xfffdf6), PICK = new Color(0x2c4a8a);
  public static String tip(String t) { return t == null ? null : "<html><body style='width:340px'>" + t + "</body></html>"; }
  public static JPanel row(JComponent... cs) { JPanel p = new Tight(new WrapLayout(FlowLayout.LEFT, 6, 2)); p.setOpaque(false); for (JComponent c : cs) p.add(c); return p; }
  /** A flat, rounded button in the screen's colours (the same on every platform's look). */
  public static class Flat extends JButton {
    final Color bg, fg;
    public Flat(String t) { this(t, FIELD, INK); }
    public Flat(String t, Color bg, Color fg) {
      super(t); this.bg = bg; this.fg = fg;
      setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false); setOpaque(false); setForeground(fg);
      setBorder(new EmptyBorder(6, 12, 6, 12)); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Color b = !isEnabled() ? new Color(0xe6dcc4) : getModel().isPressed() ? bg.darker() : getModel().isRollover() ? blend(bg, INK, 0.08) : bg;
      g.setColor(b); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
      if (bg == FIELD) { g.setColor(new Color(0xb9a77c)); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10); }
      g.dispose();
      setForeground(isEnabled() ? fg : new Color(0x9a8c6c));
      super.paintComponent(g0);
      if (!isEnabled() || FrontDoor.suppressed(this)) ReadableButton.mask(this, g0, 10);   // the greyed mask (Mark, 31 Dec 2026)
    }
  }
  public static Color blend(Color a, Color b, double k) { return new Color((int) (a.getRed() * (1 - k) + b.getRed() * k), (int) (a.getGreen() * (1 - k) + b.getGreen() * k), (int) (a.getBlue() * (1 - k) + b.getBlue() * k)); }
  /** One segment of a choice (a radio button drawn as a pill or part of a bar): filled when chosen. */
  public static class Segment extends JRadioButton {
    final boolean leftEnd, rightEnd; Color on;
    public Segment(String t, boolean leftEnd, boolean rightEnd, Color on) {
      super(t); this.leftEnd = leftEnd; this.rightEnd = rightEnd; this.on = on;
      setOpaque(false); setFocusPainted(false); setHorizontalAlignment(SwingConstants.CENTER); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      putClientProperty(TextFit.PAINTS_OWN, true);   // its text is painted below, wrapped
    }
    @Override public Dimension getPreferredSize() { FontMetrics m = getFontMetrics(getFont().deriveFont(Font.BOLD)); return new Dimension(m.stringWidth(getText()) + 22, 30); }   // room for the bold of the chosen one
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getWidth(), h = getHeight(), r = 10;
      java.awt.geom.Area a = new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, r, r));
      if (!leftEnd) a.add(new java.awt.geom.Area(new Rectangle(0, 0, r, h - 1)));
      if (!rightEnd) a.add(new java.awt.geom.Area(new Rectangle(w - 1 - r, 0, r, h - 1)));
      boolean sel = isSelected();
      g.setColor(!isEnabled() ? new Color(0xebe3cd) : sel ? on : getModel().isRollover() ? blend(FIELD, INK, 0.06) : FIELD); g.fill(a);
      g.setColor(new Color(0xb9a77c)); g.draw(a);
      g.setFont(getFont().deriveFont(sel ? Font.BOLD : Font.PLAIN));
      String t = getText();   // squeezed: smaller type, then two lines; never cut (core "Wrap, never truncate")
      g.setFont(TextFit.shrink(g, g.getFont(), t, w - 8, 9));
      FontMetrics m = g.getFontMetrics(); int n = TextFit.count(m, t, w - 8);
      if (n > 1) { g.setFont(TextFit.fitLines(g, g.getFont(), t, w - 8, Math.max(1, (h - 2) / m.getHeight()), 7)); m = g.getFontMetrics(); n = TextFit.count(m, t, w - 8); }
      if (n * m.getHeight() > h) TextFit.cut("browser segment", t);
      g.setColor(!isEnabled() ? new Color(0x9a8c6c) : sel ? Color.WHITE : INK);
      TextFit.draw(g, t, 4, (h - n * m.getHeight()) / 2.0 + m.getAscent(), w - 8, 0);
      g.dispose();
    }
  }
  /** A panel painted as a rounded block of colour, with an optional outline. */
  public static class Rounded extends JPanel {
    final Color fill, edge; final int r;
    public Rounded(LayoutManager l, Color fill, Color edge, int r) { super(l); this.fill = fill; this.edge = edge; this.r = r; setOpaque(false); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(fill); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
      if (edge != null) { g.setColor(edge); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r); }
      g.dispose();
    }
  }
  /** A panel that takes any width but only the height it needs (in a vertical box). */
  public static class Tight extends JPanel { public Tight(LayoutManager l) { super(l); } @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); } }
  /** The width of the "your game" column on the right (as CCN UE). */
  public static final int EAST_W = 390;
  /** The right column's content: as wide as its scroll pane (so rows wrap), as tall as it needs. */
  public static final class ScrollableColumn extends JPanel implements Scrollable {
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
    public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 16; }
    public boolean getScrollableTracksViewportWidth() { return true; }
    public boolean getScrollableTracksViewportHeight() { return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height; }
  }
  /** A FlowLayout whose preferred height counts the lines it wraps onto (FlowLayout's own assumes one line). */
  public static final class WrapLayout extends FlowLayout {
    public WrapLayout(int align, int h, int v) { super(align, h, v); }
    @Override public Dimension preferredLayoutSize(Container t) { return size(t, true); }
    @Override public Dimension minimumLayoutSize(Container t) { Dimension d = size(t, false); d.width -= getHgap() + 1; return d; }
    Dimension size(Container t, boolean pref) {
      synchronized (t.getTreeLock()) {
        int tw = t.getSize().width; Container c = t;
        while (tw == 0 && c.getParent() != null) { c = c.getParent(); tw = c.getSize().width; }
        if (tw == 0) tw = Integer.MAX_VALUE;
        Insets in = t.getInsets(); int max = tw - (in.left + in.right + getHgap() * 2);
        Dimension d = new Dimension(0, 0); int rw = 0, rh = 0;
        for (Component m : t.getComponents()) {
          if (!m.isVisible()) continue;
          Dimension md = pref ? m.getPreferredSize() : m.getMinimumSize();
          if (rw + md.width > max && rw > 0) { d.width = Math.max(d.width, rw); d.height += rh + getVgap(); rw = 0; rh = 0; }
          if (rw != 0) rw += getHgap();
          rw += md.width; rh = Math.max(rh, md.height);
        }
        d.width = Math.max(d.width, rw); d.height += rh;
        d.width += in.left + in.right + getHgap() * 2; d.height += in.top + in.bottom + getVgap() * 2;
        return d;
      }
    }
  }
  /** A titled group of rows (the right column). */
  public static JPanel group(String title, JComponent... rows) {
    JPanel p = new Tight(null); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setOpaque(true); p.setBackground(PAPER);
    p.setBorder(new CompoundBorder(new LineBorder(LINE, 1, true), new EmptyBorder(8, 8, 8, 8)));
    JLabel h = new JLabel(title.toUpperCase(Locale.ROOT)); h.setFont(h.getFont().deriveFont(Font.BOLD, 11f)); h.setForeground(BROWN); h.setBorder(new EmptyBorder(0, 6, 6, 0));
    h.setAlignmentX(0f); p.add(h);
    for (JComponent r : rows) { r.setAlignmentX(0f); p.add(r); p.add(Box.createVerticalStrut(2)); }
    return p;
  }
  /** The scenario list's rows (as CCN UE): the code small, the name, the year at the right; group headings in small

  /** What the list's renderer needs of a scenario row. */
  public interface Row {
    String code();
    String name();
    /** The year as the game writes it ("" for none). */
    String year();
    boolean community();
    boolean ready();
  }
  /** The scenario list's rows (as CCN UE): see the class comment. {@code rowOf} turns a tree node's user object into
   *  its {@link Row}, or null for a group heading. */
  public static final class RowRenderer implements TreeCellRenderer {
    final Function<Object, Row> rowOf;
    // laid out whenever it is sized (a renderer is painted without a peer in pictures; Container.validate needs one)
    final JPanel row = new JPanel(new BorderLayout(8, 0)) { @Override public void setBounds(int x, int y, int w, int h) { super.setBounds(x, y, w, h); if (w > 0) doLayout(); } };
    final JLabel code = new JLabel(), name = new JLabel(), year = new JLabel(), group = new JLabel();
    /** The code column's width: the widest code in the list at the codes' font, never cut ("WOTR…"; Medieval, Mark
     *  30 Dec 2026), at least {@link #CODE_MIN}. Measured again whenever the tree's root or row count changes. */
    int codeW = CODE_MIN; Object measuredRoot; int measuredRows = -1; float measuredSize;
    static final int CODE_MIN = 44, CODE_PAD = 4;
    public RowRenderer(Function<Object, Row> rowOf) {
      this.rowOf = rowOf;
      row.setBorder(new EmptyBorder(0, 6, 0, 8));
      code.setPreferredSize(new Dimension(44, 18)); row.add(code, BorderLayout.WEST); row.add(name); row.add(year, BorderLayout.EAST);
      group.setBorder(new EmptyBorder(8, 2, 2, 0));
    }
    public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean exp, boolean leaf, int rowIx, boolean focus) {
      Object u = value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getUserObject() : value;
      Row r = u == null ? null : rowOf.apply(u);
      if (r == null) {
        int n = value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getChildCount() : 0;
        group.setText(String.valueOf(u).toUpperCase(Locale.ROOT) + (n > 0 ? " · " + n : ""));
        group.setFont(t.getFont().deriveFont(Font.BOLD, 11f)); group.setForeground(BROWN);
        return group;
      }
      String text = r.name() + (r.community() ? " ✎" : "") + (r.ready() ? "" : "  ⚠");
      code.setText(r.code()); year.setText(r.year());
      code.setFont(t.getFont().deriveFont(11f)); year.setFont(code.getFont());
      measureCodes(t);
      name.setFont(t.getFont().deriveFont(sel ? Font.BOLD : Font.PLAIN));
      row.setOpaque(sel); row.setBackground(PICK);
      Color fg = sel ? Color.WHITE : r.ready() ? INK : new Color(0x8a8070), small = sel ? new Color(0xdfe6f5) : BROWN;
      name.setForeground(fg); code.setForeground(small); year.setForeground(small);
      // the row runs to the list's right edge, so the years line up
      int w = t.getParent() instanceof JViewport ? t.getParent().getWidth() : t.getWidth(); if (w < 100) w = 314;
      int ind = 20; if (t.getUI() instanceof javax.swing.plaf.basic.BasicTreeUI) { javax.swing.plaf.basic.BasicTreeUI ui = (javax.swing.plaf.basic.BasicTreeUI) t.getUI(); ind = ui.getLeftChildIndent() + ui.getRightChildIndent(); }
      int x0 = (value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getLevel() : 2) * ind;
      int rw = Math.max(160, w - x0 - 2);
      // the name wraps onto more lines, never cut with "…" (core standard "Wrap, never truncate"; Mark, 30 Nov 2026):
      // the room between the code and the year, measured; the row grows to hold the lines (the tree's rows are sized
      // by the renderer: rowHeight 0)
      FontMetrics fm = name.getFontMetrics(name.getFont());
      int room = Math.max(40, rw - 14 - codeW - 16 - (r.year().isEmpty() ? 0 : year.getFontMetrics(year.getFont()).stringWidth(r.year())));
      java.util.List<String> lines = TextFit.lines(fm, text, room);
      if (lines.size() <= 1) name.setText(text);
      else { StringBuilder h = new StringBuilder("<html>"); for (int i = 0; i < lines.size(); i++) h.append(i > 0 ? "<br>" : "").append(esc(lines.get(i))); name.setText(h.append("</html>").toString()); }
      int va = lines.size() > 1 ? SwingConstants.TOP : SwingConstants.CENTER;   // more lines: the code and year beside the first
      code.setVerticalAlignment(va); year.setVerticalAlignment(va); name.setVerticalAlignment(va);
      EmptyBorder pad = new EmptyBorder(lines.size() > 1 ? 4 : 0, 0, 0, 0); code.setBorder(pad); year.setBorder(pad); name.setBorder(pad);
      row.setPreferredSize(new Dimension(rw, Math.max(26, lines.size() * fm.getHeight() + 8)));
      code.setPreferredSize(new Dimension(codeW, 18));
      if (t.getRowHeight() != 0) { JTree tt = t; SwingUtilities.invokeLater(() -> tt.setRowHeight(0)); }   // rows sized by the renderer
      return row;
    }
    /** Sets {@link #codeW} from every row of the tree's model (all of them, collapsed groups too). */
    void measureCodes(JTree t) {
      Object root = t.getModel() == null ? null : t.getModel().getRoot();
      int n = root instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) root).getLeafCount() : 0;
      float size = code.getFont().getSize2D();
      if (root == measuredRoot && n == measuredRows && size == measuredSize) return;
      measuredRoot = root; measuredRows = n; measuredSize = size;
      FontMetrics fm = code.getFontMetrics(code.getFont()); int w = 0;
      if (root instanceof DefaultMutableTreeNode)
        for (java.util.Enumeration<?> e = ((DefaultMutableTreeNode) root).depthFirstEnumeration(); e.hasMoreElements(); ) {
          Object u = ((DefaultMutableTreeNode) e.nextElement()).getUserObject();
          Row r = u == null ? null : rowOf.apply(u);
          if (r != null && r.code() != null) w = Math.max(w, fm.stringWidth(r.code()));
        }
      codeW = Math.max(CODE_MIN, w + CODE_PAD);
    }
  }
}
