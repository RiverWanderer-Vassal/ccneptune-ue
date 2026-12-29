package ccue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The scenario browser's map switches, a column of small buttons under the map's zoom buttons (CCN UE, Mark, 11 Nov
 * 2026: "the options above the scenario list that relate to the map would be better as buttons below the existing map
 * zoom/recentre buttons"). Each shows what it changes to and is named on hover: the other side's view, the printed set-up
 * sheet or the Vassal battlefield, tilted or flat, Terrain only (a block crossed out) or the pieces back, the Game pieces
 * list on or off and saving it, and the battlefield in its own window. A button that would do nothing is greyed (Mark,
 * 12 Nov 2026). They act on the press, not the click (Mark, 12 Nov 2026: "I sometimes have to press show map buttons
 * twice"). In a detached battlefield window the same column, less the list and saving it (Mark, 6 Dec 2026).
 *
 * <p>Game-free (from CCN UE's ScenarioBrowser.MapButtons, core v0.157.0): the game says which buttons it has, their state
 * and words, and what each press does ({@link Host}).
 */
public final class MapButtons extends JComponent {
  public static final int W = 28, H = 26, STEP = 30;
  /** CCN's place for the column: this far down the map, under the zoom buttons. */
  public static final int TOP = 100;

  public enum Kind {
    /** The other side's army at the bottom. */ SWAP,
    /** The printed set-up sheet or the Vassal battlefield. */ VIEW,
    /** Tilted or flat. */ TILT,
    /** The battlefield without its units and Leaders. */ TERRAIN_ONLY,
    /** The Game pieces list instead of the map. */ LIST,
    /** The Game pieces list saved as a text file. */ SAVE_LIST,
    /** The battlefield in its own window. */ WINDOW
  }

  /** The game's side of the buttons. */
  public interface Host {
    /** Pressed (the button's action). */
    void press(Kind k);
    /** Whether a press would do something now (else greyed). */
    boolean enabled(Kind k);
    /** Shown as on (the list shown, the battlefield tilted). */
    default boolean on(Kind k) { return false; }
    /** The hover words. */
    String tip(Kind k);
    /** VIEW: the printed sheet is shown (the button offers the Vassal battlefield). */
    default boolean sheetShown() { return false; }
    /** TERRAIN_ONLY: the pieces are hidden now (the button offers them back). */
    default boolean terrainOnly() { return false; }
    /** TILT: tilted now (the button offers flat). */
    default boolean tilted() { return false; }
    /** WINDOW: the battlefield is in its own window now (the button offers it back). */
    default boolean windowOpen() { return false; }
    /** The Vassal logo for VIEW (null: a "V"). */
    default BufferedImage vassalLogo() { return null; }
  }

  final Host host;
  final Kind[] kinds;

  /** The buttons in this order, top down (CCN: SWAP, VIEW, TILT, TERRAIN_ONLY, LIST, SAVE_LIST, WINDOW). */
  public MapButtons(Host host, Kind... kinds) {
    this.host = host; this.kinds = kinds.clone();
    setOpaque(false); ToolTipManager.sharedInstance().registerComponent(this); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addMouseListener(new MouseAdapter() {
      @Override public void mousePressed(MouseEvent e) {
        if (!SwingUtilities.isLeftMouseButton(e)) return; ToolTipManager.sharedInstance().mouseExited(e);
        Kind k = at(e.getPoint()); if (k != null && host.enabled(k)) { host.press(k); repaint(); }
      }
    });
  }
  /** The buttons shown. */
  public Kind[] kinds() { return kinds.clone(); }
  /** The column's height. */
  public int height() { return kinds.length == 0 ? 0 : STEP * (kinds.length - 1) + H + 2; }
  @Override public Dimension getPreferredSize() { return new Dimension(W + 1, height()); }
  /** The button under a point, or null. */
  public Kind at(Point p) { int i = p.y / STEP; return p.x >= 0 && p.x < W && i >= 0 && i < kinds.length && p.y - i * STEP < H ? kinds[i] : null; }
  @Override public String getToolTipText(MouseEvent e) { Kind k = at(e.getPoint()); return k == null ? null : Tip.wrap(host.tip(k)); }

  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    for (int i = 0; i < kinds.length; i++) {
      Kind k = kinds[i]; int y = i * STEP;
      g.setColor(host.on(k) ? new Color(0xe9dcb5) : new Color(0xfbf8f0)); g.fillRoundRect(0, y, W, H, 7, 7);   // opaque: map names must not show through
      g.setColor(new Color(0x8c7a52)); g.drawRoundRect(0, y, W, H, 7, 7);
      Graphics2D q = (Graphics2D) g.create(); q.translate(0, y);
      if (!host.enabled(k)) q.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
      icon(q, k, host);
      q.dispose();
    }
    g.dispose();
  }

  /** A button's picture, in a W x H box at the origin. */
  public static void icon(Graphics2D q, Kind k, Host host) {
    switch (k) {
      case VIEW: if (host.sheetShown()) vassalIcon(q, host.vassalLogo()); else sheetIcon(q); break;
      case TERRAIN_ONLY: blockIcon(q, !host.terrainOnly()); break;
      case LIST: listIcon(q); break;
      case SWAP: swapIcon(q); break;
      case WINDOW: BoardButtons.windowIcon(q, new Rectangle(-1, -2, W, H), host.windowOpen()); break;
      case TILT: tiltIcon(q, !host.tilted()); break;
      default: saveIcon(q);
    }
  }
  /** The board as a trapezium with a block standing on it (tilted); or flat, seen from above. */
  static void tiltIcon(Graphics2D g, boolean tilted) {
    g.setStroke(new BasicStroke(1.4f));
    java.awt.geom.Path2D b = new java.awt.geom.Path2D.Double();
    if (tilted) { b.moveTo(8, 9); b.lineTo(W - 8, 9); b.lineTo(W - 3, H - 5); b.lineTo(3, H - 5); }
    else { b.moveTo(5, 6); b.lineTo(W - 5, 6); b.lineTo(W - 5, H - 6); b.lineTo(5, H - 6); }
    b.closePath();
    g.setColor(new Color(0xd9c58e)); g.fill(b); g.setColor(new Color(0x5c4a2a)); g.draw(b);
    g.setColor(new Color(0x2f5fa8));
    if (tilted) g.fillRect(W / 2 - 3, 6, 6, 9); else g.fillRect(W / 2 - 3, H / 2 - 3, 6, 6);
  }
  /** "GMT" in white on red: the printed sheet (drawn, not GMT's logo art). */
  static void sheetIcon(Graphics2D g) {
    g.setColor(new Color(0xc8102e)); g.fillRoundRect(3, 6, W - 6, H - 12, 4, 4);
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 9)); FontMetrics fm = g.getFontMetrics();
    g.drawString("GMT", (W - fm.stringWidth("GMT")) / 2f, H / 2f + fm.getAscent() / 2f - 1.5f);
  }
  static void vassalIcon(Graphics2D g, BufferedImage v) {
    if (v != null) g.drawImage(v, 4, 3, W - 8, H - 6, null);
    else { g.setColor(new Color(0x2b2b2b)); g.setFont(new Font("SansSerif", Font.BOLD, 14)); FontMetrics fm = g.getFontMetrics(); g.drawString("V", (W - fm.stringWidth("V")) / 2f, 19); }
  }
  /** A unit block (front, top and side); crossed out for "Terrain only". */
  static void blockIcon(Graphics2D g, boolean crossed) {
    int x = 7, y = 9, s = 11, d = 4;
    g.setColor(new Color(0x2a4a8a)); g.fillPolygon(new int[] { x, x + d, x + s + d, x + s }, new int[] { y, y - d, y - d, y }, 4);
    g.setColor(new Color(0x1d3566)); g.fillPolygon(new int[] { x + s, x + s + d, x + s + d, x + s }, new int[] { y, y - d, y + s - d, y + s }, 4);
    g.setColor(new Color(0x364f81)); g.fillRect(x, y, s, s);
    g.setColor(new Color(0xbcd8ee)); g.fillRect(x + 2, y + 2, s - 4, s - 5);
    if (crossed) { g.setColor(new Color(0xc8102e)); g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.drawLine(5, H - 5, W - 5, 4); }
  }
  static void listIcon(Graphics2D g) {
    g.setColor(new Color(0x2b2b2b));
    for (int k = 0; k < 3; k++) { int y = 7 + k * 5; g.fillRect(6, y, 3, 3); g.fillRect(11, y + 1, 11, 2); }
  }
  /** A page with an arrow down into it: the list saved as a text file. */
  static void saveIcon(Graphics2D g) {
    g.setColor(new Color(0xfbf8f0)); g.fillRect(8, 6, 12, 15);
    g.setColor(new Color(0x2b2b2b)); g.setStroke(new BasicStroke(1.2f)); g.drawRect(8, 6, 12, 15);
    for (int k = 0; k < 3; k++) g.drawLine(10, 9 + k * 3, 15, 9 + k * 3);
    g.setColor(new Color(0x1d5a2a)); g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.drawLine(18, 11, 18, 20); g.drawLine(18, 20, 15, 17); g.drawLine(18, 20, 21, 17);
  }
  /** Two arrows, up and down: the other side's view. */
  static void swapIcon(Graphics2D g) {
    g.setColor(new Color(0x2b2b2b)); g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.drawLine(10, 6, 10, 20); g.drawLine(10, 6, 7, 9); g.drawLine(10, 6, 13, 9);
    g.drawLine(18, 6, 18, 20); g.drawLine(18, 20, 15, 17); g.drawLine(18, 20, 21, 17);
  }
}
