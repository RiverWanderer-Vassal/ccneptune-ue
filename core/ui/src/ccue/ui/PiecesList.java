package ccue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's Game pieces list (CCN UE, Mark, 10 and 11 Nov 2026: "Icon xNumber ... spaced on same row (new
 * row per army), same for terrain. Mouseover give more details"): headings (a side, the terrain) and rows (an army, the
 * markers, the tiles), each piece a picture with its count; a row wraps when wider than the pane; titles wrap, never cut.
 * Blocks are drawn at one scale so each keeps its true size against the others ({@link #BLOCK}); terrain tiles half as
 * large again as the other pictures. Zoom in, zoom out and fit (the largest zoom at which the whole list fits the pane),
 * kept for the session once set (Mark, 12 Nov 2026). An optional tick on a heading ({@link Group#fwChoice}: CCN's "List
 * field works apart"). The list as plain text ({@link #text}).
 *
 * <p>Game-free (from CCN UE's ScenarioPieces, core v0.157.0): the game fills {@link #groups} from its scenario and may give
 * each piece a hover card ({@link #cardFor}, {@link #showCard}, {@link #hideCard}); pieces without one show their hover text.
 */
public class PiecesList extends JComponent implements Scrollable {
  public static final Color INK = new Color(0x2b2418), SOFT = new Color(0x6b5a37), RULE = new Color(0xc9b88f), PAPER = new Color(0xfffdf6);
  /** One piece in a row: a picture (or text), how many, and its hover text. */
  public static class Entry {
    public final BufferedImage pic; public String text; public final int count; public final String tip;
    /** A block: drawn at the blocks' one scale (its true size against the others), not fitted to the row. */
    public boolean block;
    public Entry(BufferedImage pic, String text, int count, String tip) { this.pic = pic; this.text = text; this.count = count; this.tip = tip; }
    public Entry asBlock() { block = pic != null; return this; }
    /** A terrain tile: drawn half as large again as the list's pictures (Mark, 12 Nov 2026). */
    public boolean tile;
    public Entry asTile() { tile = pic != null; return this; }
    /** Where its hover card comes from (the game's: CCN a hex) and which card; null: its hover text. */
    public Object at; public String card;
    public Entry card(Object at, String kind) { this.at = at; card = kind; return this; }
    /** Its name in the text list, and (Leaders) their names. */
    public String name; public List<String> names;
    public Entry named(String n) { name = n; if (pic == null && text == null) text = n; return this; }   // a picture missing: its name
  }
  /** A side's heading (big) or a row: its title at the left and its pieces. */
  public static class Group {
    public final String title; public final Color colour; public final boolean big; public final List<Entry> entries = new ArrayList<>();
    /** This heading carries the list's tick ({@link #chipText}). */
    public boolean fwChoice;
    public Group(String title, Color colour, boolean big) { this.title = title; this.colour = colour; this.big = big; }
  }
  public final List<Group> groups = new ArrayList<>();
  /** The tick's words and hover text. */
  public String chipText = "", chipTip = "";
  /** Whether the tick is ticked (the game's). */
  protected boolean chipOn() { return false; }
  /** The tick pressed (the game rebuilds the list). */
  protected void chipPressed() { }
  /** Whether pieces have hover cards (else their hover text). */
  protected boolean hasCards() { return false; }
  /** A piece's hover card, or null. */
  protected JComponent cardFor(Entry e) { return null; }
  /** Shows a card near a point on screen (the game's popup). */
  protected void showCard(Entry e, JComponent card, Point screen) { }
  /** Hides the card shown. */
  protected void hideCard() { }

  public PiecesList() {
    setOpaque(true); setBackground(PAPER); ToolTipManager.sharedInstance().registerComponent(this);
    addMouseMotionListener(new java.awt.event.MouseMotionAdapter() { @Override public void mouseMoved(java.awt.event.MouseEvent ev) { setCursor(Cursor.getPredefinedCursor(onChip(ev.getPoint()) ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); hoverCard(ev); } });
    addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseExited(java.awt.event.MouseEvent ev) { hovered = null; hideCard(); }
      @Override public void mousePressed(java.awt.event.MouseEvent ev) {
        if (!SwingUtilities.isLeftMouseButton(ev) || !onChip(ev.getPoint())) return;
        chipPressed(); changed();
      }
    });
  }
  Entry hovered;
  static final String CHIP = "fw-apart";
  /** The point (on screen) is on the tick. */
  public boolean onChip(Point screenLocal) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (screenLocal.x / zoom), (int) (screenLocal.y / zoom));
    for (Object[] o : at) if (CHIP.equals(o[0]) && ((Rectangle) o[1]).contains(p)) return true;
    return false;
  }
  /** The tick's width at the list's font: its box and its words. */
  int chipW(FontMetrics fm) { return 14 + 5 + fm.stringWidth(chipText) + 4; }
  /** The piece under a point, or null. */
  public Entry entryAt(Point screenLocal) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (screenLocal.x / zoom), (int) (screenLocal.y / zoom));
    for (Object[] o : at) if (o[0] instanceof Entry && ((Rectangle) o[1]).contains(p)) return (Entry) o[0];
    return null;
  }
  void hoverCard(java.awt.event.MouseEvent ev) {
    Entry e = entryAt(ev.getPoint());
    if (e == hovered) return;
    hovered = e; hideCard();
    if (e == null || e.at == null || !hasCards()) return;
    JComponent c = cardFor(e);
    if (c == null) return;
    Point sp = new Point(ev.getPoint()); SwingUtilities.convertPointToScreen(sp, this);
    showCard(e, c, new Point(sp.x + 18, sp.y + 12));
  }

  /**
   * The list as plain text: the heading lines given, then each heading, each row's title and its pieces with their counts
   * ("  3 × Line Infantry"), Leaders by name under leadersLine(row title, count).
   */
  public String text(List<String> head, java.util.function.BiFunction<String, Integer, String> leadersLine) {
    String nl = System.lineSeparator();
    StringBuilder b = new StringBuilder();
    for (String h : head) b.append(h).append(nl);
    for (Group gr : groups) {
      if (gr.big) { b.append(nl).append(gr.title).append(nl); continue; }
      if (!gr.title.isEmpty()) b.append("  ").append(gr.title).append(nl);
      String in = gr.title.isEmpty() ? "  " : "    ";
      for (Entry e : gr.entries) {
        if (e.names != null) {
          b.append(in).append(leadersLine.apply(gr.title, e.count)).append(':').append(nl);
          for (String n : e.names) b.append(in).append("  ").append(n).append(nl);
        } else b.append(in).append(String.format("%3d", e.count)).append(" \u00d7 ").append(e.name != null ? e.name : e.text).append(nl);
      }
    }
    return b.toString();
  }

  // ---------------------------------------------------------------- layout and painting
  /** Margins, row height, picture height (stickers the same height, as GMT prints them: artillery wider), heading
   *  height, the gap between pieces and the width of a row's title. */
  static final int PAD = 12, ROW = 46, PIC = 30, HEAD = 28, GAP = 10, TITLE = 84;
  /** The blocks' one scale: a cavalry or artillery block (122 pixels high in the art) 32 high, so a Leader's block (152)
   *  is 40 and an infantry block (102) 27, as they stand on the table. */
  public static double BLOCK = 32 / 122.0;
  /** A piece's picture width: a block at the blocks' scale; else at the list's picture height (a hex tile as wide as it
   *  is high; a counter by its own shape). */
  static int picW(Entry e) {
    if (e.pic == null) return 0;
    if (e.block) return (int) Math.round(e.pic.getWidth() * BLOCK);
    int ph = e.tile ? TILE : PIC;
    double k = ph / (double) e.pic.getHeight();
    return (int) Math.round(Math.min(e.pic.getWidth() * k, ph * 1.6));
  }
  /** A piece's picture height (see picW). */
  static int picH(Entry e) { return e.pic == null ? 0 : e.block ? (int) Math.round(e.pic.getHeight() * BLOCK) : Math.min(e.tile ? TILE : PIC, (int) Math.round(e.pic.getHeight() * picW(e) / (double) e.pic.getWidth())); }
  /** Terrain tiles half as large again as the other pictures (Mark, 12 Nov 2026), and their row as tall as it needs. */
  static final int TILE = 45;
  static int rowH(Group gr) { int h = ROW; for (Entry e : gr.entries) h = Math.max(h, picH(e) + 10); return h; }
  /** Lays the list out for a width: each heading's and piece's box, and the height used. */
  public int layout(Graphics2D g, int w, List<Object[]> out) {
    Font base = font(); FontMetrics fm = g.getFontMetrics(base.deriveFont(Font.BOLD));
    int y = PAD;
    for (Group gr : groups) {   // a title too long for its place wraps and the group grows (core "Wrap, never truncate")
      if (gr.big) {
        FontMetrics bm = g.getFontMetrics(base.deriveFont(Font.BOLD, base.getSize2D() + 3));
        int cw = gr.fwChoice ? chipW(g.getFontMetrics(base)) + 12 : 0;   // the tick at the heading's right
        int hh = HEAD + (TextFit.count(bm, gr.title, w - 2 * PAD - cw) - 1) * bm.getHeight();
        if (out != null) out.add(new Object[] { gr, new Rectangle(PAD, y, w - 2 * PAD - cw, hh) });
        if (out != null && cw > 0) {   // about ten letters right of the heading (Mark, 18 Dec 2026), at the right if it can't
          int cx = PAD + bm.stringWidth(gr.title) + 10 * g.getFontMetrics(base).charWidth('n');
          if (cx + cw - 12 > w - PAD) cx = w - PAD - cw + 12;
          out.add(new Object[] { CHIP, new Rectangle(cx, y + 2, cw - 12, HEAD - 6) });
        }
        y += hh + 6; continue;
      }
      int x0 = PAD + (gr.title.isEmpty() ? 0 : TITLE), x = x0, rh = rowH(gr), top = y;
      Object[] title = null;
      if (out != null && !gr.title.isEmpty()) out.add(title = new Object[] { gr, new Rectangle(PAD, y, TITLE - 6, rh) });
      for (Entry e : gr.entries) {
        int ew = (e.pic != null ? picW(e) : fm.stringWidth(e.text) + 6) + 4 + fm.stringWidth("×" + e.count);
        if (x > x0 && x + ew > w - PAD) { x = x0; y += rh; }
        if (out != null) out.add(new Object[] { e, new Rectangle(x, y, ew, rh) });
        x += ew + GAP;
      }
      int th = gr.title.isEmpty() ? 0 : TextFit.count(fm, gr.title, TITLE - 6) * fm.getHeight() + 4;
      y = Math.max(y + rh, top + th);
      if (title != null) ((Rectangle) title[1]).height = y - top;
      y += 2;
    }
    return y + PAD;
  }
  Font font() { return getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12); }
  Graphics2D measure() { return new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics(); }
  /** The list's zoom (Mark, 11 Nov 2026: "Need zoom / centre button for inventory"): 1 as laid out; the fit button picks
   *  the largest zoom at which the whole list fits the pane's height. */
  /** Kept for the VASSAL session once set: every scenario's list opens at it (Mark, 12 Nov 2026: "inventory zoom levels
   *  should persist once set"). */
  public static double zoom = 1;
  static final double MIN = 0.5, MAX = 3;
  /** Told when the zoom or the scroll position changes, so the zoom buttons can grey out what would do nothing. */
  public Runnable onChange;
  int logicalW(int w) { return (int) Math.max(300, w / zoom); }
  public boolean canZoomIn() { return zoom < MAX - 1e-6; }
  public boolean canZoomOut() { return zoom > MIN + 1e-6; }
  public void zoomBy(double k) { zoom = Math.max(MIN, Math.min(MAX, zoom * k)); changed(); }
  /** The largest zoom at which the whole list fits the pane (the pane's height and width). */
  public double fitValue() {
    int vw = getParent() instanceof JViewport ? getParent().getWidth() : getWidth(), vh = getParent() instanceof JViewport ? getParent().getHeight() : getHeight();
    if (vw <= 0 || vh <= 0) return zoom;
    Graphics2D g = measure();
    try { double best = MIN; for (double z = MIN; z <= MAX + 0.001; z += 0.05) if (layout(g, (int) Math.max(300, vw / z), null) * z <= vh) best = z; return Math.round(best * 100) / 100.0; } finally { g.dispose(); }
  }
  /** Scrolled away from the top. */
  boolean scrolled() { return getParent() instanceof JViewport && ((JViewport) getParent()).getViewPosition().y > 0; }
  /** Re-centre: fit the list to the pane and bring it back into view; nothing to do when it already is (greyed). */
  public boolean canFit() { return Math.abs(fitValue() - zoom) > 0.005 || scrolled(); }
  public void fitZoom() {
    zoom = fitValue();
    if (getParent() instanceof JViewport) ((JViewport) getParent()).setViewPosition(new Point(0, 0));
    changed();
  }
  public void changed() { revalidate(); repaint(); if (onChange != null) SwingUtilities.invokeLater(onChange); }
  @Override public Dimension getPreferredSize() {
    int w = getParent() instanceof JViewport ? getParent().getWidth() : Math.max(getWidth(), 600);
    Graphics2D g = measure(); try { return new Dimension(w, (int) Math.ceil(layout(g, logicalW(w), null) * zoom)); } finally { g.dispose(); }
  }
  /** Hover text for the markers; a piece has its card instead (hoverCard). */
  @Override public String getToolTipText(java.awt.event.MouseEvent ev) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (ev.getX() / zoom), (int) (ev.getY() / zoom));
    for (Object[] o : at) if (CHIP.equals(o[0]) && ((Rectangle) o[1]).contains(p)) return Tip.wrap(chipTip);
    for (Object[] o : at) if (o[0] instanceof Entry && ((Rectangle) o[1]).contains(p)) { if (((Entry) o[0]).at != null && hasCards()) return null; String t = ((Entry) o[0]).tip; return Tip.wrap(t != null && t.indexOf('<') >= 0 && !t.regionMatches(true, 0, "<html>", 0, 6) ? "<html>" + t + "</html>" : t); }   // its bold and line breaks shown, not as text
    return null;
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(getBackground()); g.fillRect(0, 0, getWidth(), getHeight());
    g.scale(zoom, zoom);
    List<Object[]> at = new ArrayList<>(); layout(g, logicalW(getWidth()), at);
    Font base = font();
    for (Object[] o : at) {
      Rectangle r = (Rectangle) o[1];
      if (o[0] instanceof Group) {
        Group gr = (Group) o[0];
        g.setFont(base.deriveFont(Font.BOLD, gr.big ? base.getSize2D() + 3 : base.getSize2D())); g.setColor(gr.big ? gr.colour : SOFT);
        FontMetrics fm = g.getFontMetrics(); String t = gr.title; int n = TextFit.count(fm, t, r.width);
        TextFit.draw(g, t, r.x, gr.big ? r.y + fm.getAscent() + 4 : n == 1 ? r.y + (Math.min(r.height, rowH(gr)) + fm.getAscent() - fm.getDescent()) / 2 : r.y + fm.getAscent() + 2, r.width, -1);
        if (gr.big) { g.setColor(RULE); g.drawLine(r.x, r.y + r.height, logicalW(getWidth()) - PAD, r.y + r.height); }
        continue;
      }
      if (CHIP.equals(o[0])) {   // a tick box and its words, as a check box
        g.setFont(base); FontMetrics fm = g.getFontMetrics(); int by = r.y + (r.height - 13) / 2;
        g.setColor(PAPER); g.fillRoundRect(r.x, by, 13, 13, 3, 3); g.setColor(SOFT); g.drawRoundRect(r.x, by, 13, 13, 3, 3);
        if (chipOn()) { g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(INK); g.drawPolyline(new int[] { r.x + 3, r.x + 6, r.x + 11 }, new int[] { by + 7, by + 10, by + 3 }, 3); g.setStroke(new BasicStroke(1f)); }
        g.setColor(INK); g.drawString(chipText, r.x + 19, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
        continue;
      }
      Entry e = (Entry) o[0];
      int px = r.x, pw;
      g.setFont(base.deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics();
      if (e.pic != null) {   // each picture on the row's middle line
        pw = picW(e); int h = picH(e);
        g.drawImage(e.pic, px, r.y + (r.height - h) / 2, pw, h, null);
      } else { g.setColor(INK); g.drawString(e.text, px, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2); pw = fm.stringWidth(e.text) + 6; }
      g.setColor(INK); g.drawString("×" + e.count, px + pw + 4, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
    g.dispose();
  }
  @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
  @Override public int getScrollableUnitIncrement(Rectangle v, int o, int d) { return 20; }
  @Override public int getScrollableBlockIncrement(Rectangle v, int o, int d) { return Math.max(20, v.height - 40); }
  @Override public boolean getScrollableTracksViewportWidth() { return true; }
  @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
