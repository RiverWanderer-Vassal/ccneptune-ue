package ccue.ui;

import ccue.engine.Side;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track (core standard "The Victory Banner track"; Mark, 9 Nov 2026, CCN #114), opened by clicking
 * the banner count on its bar: in the order they were won, the block of each enemy unit eliminated (its strength at the
 * start of the combat that eliminated it, before that combat's hits and retreat losses: never its full strength) or leader lost, the objective tile for each permanent objective banner, a banner for anything else, the
 * turn under each; then, past a faint line, the temporary banners held now (an hourglass, the objective's name under
 * it); then the banners still to win as empty numbered slots. A floating, resizeable window owned by the game's window,
 * never always on top; it stays until its close box or a second click on the count; the slots scale with it.
 *
 * From CCN UE ({@code ccnue.ui.BannerTrack}, temporary banners, objective tiles, named leaders) and CCA UE (army-coloured
 * block backs, banners with no log entry), in core v0.124.0. The game says what each slot shows through {@link Host}.
 */
public final class BannerTrack extends JComponent {
  /** One slot on the track. */
  public static final class Slot {
    /** The art drawn in the slot (a block, an objective tile, the side's banner). */
    public BufferedImage art;
    /** The art's share of the slot (1 fills it). */
    public double scale = 1;
    /** The slot's back (null: none). {@link #SHADE} is the plain dark back. */
    public Color back;
    /** The side's banner drawn small in the slot's lower right (an objective banner). */
    public boolean corner;
    /** The number in a round badge, lower right, or null: a unit's strength at the start of the combat that eliminated it. */
    public String badge;
    /** The words under the slot: the turn it was won, or for a held banner the objective's name (fitted, wrapped). */
    public String under;
    /** The hover text (wrapped by {@link Tip#wrap}). */
    public String tip;
    /** An hourglass in the upper left (a temporary banner). */
    public boolean hourglass;
    /** The slot shows the side's banner ({@link Host#banner}) as its art. */
    public boolean bannerArt;

    /** A block: an eliminated unit or a lost leader. back: the army colour behind the block (shrinks it a little), or null. */
    public static Slot unit(BufferedImage art, Color back, String badge, String under, String tip) {
      Slot s = new Slot(); s.art = art; s.back = back; s.scale = back != null ? 0.86 : 1; s.badge = badge; s.under = under; s.tip = tip; return s;
    }
    /** A permanent objective banner: the objective's tile with the side's banner in its corner. */
    public static Slot objective(BufferedImage tile, String under, String tip) {
      Slot s = new Slot(); s.art = tile; s.back = SHADE; s.scale = 0.86; s.corner = true; s.under = under; s.tip = tip; return s;
    }
    /** Any other banner (a camp, a unit off the far edge, a special rule): the side's banner, words on hover. */
    public static Slot banner(String under, String tip) { Slot s = new Slot(); s.bannerArt = true; s.back = SHADE; s.scale = 0.8; s.under = under; s.tip = tip; return s; }
    /** A temporary banner held now: the objective's tile, banner corner, hourglass, its name under it. */
    public static Slot held(BufferedImage tile, String name, String tip) {
      Slot s = objective(tile, name, tip); s.hourglass = true; return s;
    }
  }

  /** What the game supplies. */
  public interface Host {
    /** The window's title ("British Victory Banners"). */
    String title();
    /** The side's colour (the window's background is a darker gradient of it). */
    Color sideColor();
    /** Banners the side needs to win. */
    int needed();
    /** The banners won, in order, as shown so far (a banner still being won on the battlefield is left out until shown). */
    List<Slot> won();
    /** Banners the side has now, shown or not (sizes the window as it opens). */
    default int count() { return won().size() + held().size(); }
    /** The temporary banners held now, one slot per banner (empty for none). */
    default List<Slot> held() { return Collections.emptyList(); }
    /** The side's banner image (for {@link Slot#banner} and the objective corner). */
    BufferedImage banner();
    /** Anything the game does to its windows (a client property, a key binding). */
    default void decorate(JDialog d) {}
    /** True while the board shows Labels or One block: strengths in Medieval's numeral, else the small black disc. */
    default boolean numeral() { return false; }
  }

  private static final Map<Side, Window> open = new EnumMap<>(Side.class);
  private static final Map<Side, BannerTrack> tracks = new EnumMap<>(Side.class);
  /** The plain dark slot back. */
  public static final Color SHADE = new Color(0, 0, 0, 45);

  /**
   * Opens side s's track under near (the bar with the count), or closes it on a second click. owner: any component in
   * the game's window, which owns the track.
   */
  public static void toggle(Component near, Component owner, Side s, Host h) {
    Window f = open.get(s);
    if (f != null && f.isDisplayable()) { f.dispose(); open.remove(s); tracks.remove(s); return; }
    if (GraphicsEnvironment.isHeadless()) return;
    BannerTrack t = new BannerTrack(h);
    JDialog d = new JDialog(owner == null ? null : SwingUtilities.getWindowAncestor(owner), h.title(), Dialog.ModalityType.MODELESS);
    // never always on top (core standards, "Module windows stay with the module"; Mark, 21 Nov 2026)
    d.setAutoRequestFocus(false);
    h.decorate(d);
    d.add(t); d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { open.remove(s); tracks.remove(s); } });
    d.setSize(t.preferredWidth(), 168);
    if (near != null && near.isShowing()) {   // under the bar, kept on the screen
      Point p = near.getLocationOnScreen();
      Rectangle sb = near.getGraphicsConfiguration() != null ? near.getGraphicsConfiguration().getBounds() : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
      int x = Math.max(sb.x, Math.min(p.x + 40, sb.x + sb.width - d.getWidth())), y = p.y + near.getHeight() + 6;
      if (y + d.getHeight() > sb.y + sb.height) y = Math.max(sb.y, p.y - d.getHeight() - 6);
      d.setLocation(x, y);
    }
    d.setVisible(true);
    open.put(s, d); tracks.put(s, t);
  }
  /** Whether side s's track is open. */
  public static boolean isOpen(Side s) { Window f = open.get(s); return f != null && f.isDisplayable(); }
  /** Repaints any open tracks (after each step of play). */
  public static void refreshAll() { for (BannerTrack t : tracks.values()) t.repaint(); }
  /** Closes them all (a game closed). */
  public static void closeAll() { for (Window f : new ArrayList<>(open.values())) f.dispose(); open.clear(); tracks.clear(); }

  final Host h;
  /** What each slot shows, for the hover text, filled as it paints. */
  final List<Rectangle> at = new ArrayList<>(); final List<String> tips = new ArrayList<>();

  public BannerTrack(Host h) { this.h = h; setToolTipText(""); setOpaque(true); }
  int preferredWidth() { int n = Math.max(h.needed(), h.count()) + 1; return Math.min(1400, Math.max(420, 24 + n * 62)); }

  @Override public String getToolTipText(MouseEvent e) {
    for (int i = 0; i < at.size(); i++) if (at.get(i).contains(e.getPoint())) return tips.get(i);
    return null;
  }

  /** The slot layout for w x h: {size, columns} (as large as fits, one row if it can). */
  static int[] layout(int W, int H, int slots, int gapLine) {
    int pad = 12, best = 24, cols = slots;
    for (int r = 1; r <= Math.max(1, slots); r++) {
      int c = (slots + r - 1) / r;
      int sw = (W - 2 * pad - gapLine - (c - 1) * 6) / Math.max(1, c), sh = (H - 2 * pad - (r - 1) * 8) / r;
      int size = Math.min(sw, (int) (sh / 1.32));
      if (size > best) { best = size; cols = c; }
    }
    return new int[] { Math.max(20, best), Math.max(1, cols) };
  }

  @Override protected void paintComponent(Graphics g0) {
    Graphics2D gr = (Graphics2D) g0.create();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int W = getWidth(), H = getHeight();
    Color sc = h.sideColor();
    gr.setPaint(new GradientPaint(0, 0, sc.darker().darker(), 0, H, sc.darker()));
    gr.fillRect(0, 0, W, H);
    at.clear(); tips.clear();
    paintSlots(gr, W, H);
    gr.dispose();
  }

  void paintSlots(Graphics2D gr, int W, int H) {
    List<Slot> won = h.won(), held = h.held();
    if (won == null) return;
    if (held == null) held = Collections.emptyList();
    int tempN = held.size(), slots = Math.max(h.needed(), won.size() + tempN);   // the sides' numbers may differ
    int pad = 12, gapLine = tempN > 0 ? 14 : 0;
    int[] lay = layout(W, H, slots, gapLine);
    int sz = lay[0], cols = lay[1], cellH = (int) (sz * 1.32), step = sz + 6;
    BufferedImage vb = h.banner();
    Font num = new Font("SansSerif", Font.BOLD, Math.max(10, sz / 4)), small = new Font("SansSerif", Font.PLAIN, Math.max(9, sz / 6));
    for (int i = 0; i < slots; i++) {
      int row = i / cols, col = i % cols;
      boolean isTemp = i >= won.size() && i < won.size() + tempN;
      int x = pad + col * step + (isTemp ? gapLine : 0), y = pad + row * (cellH + 8);
      Rectangle cell = new Rectangle(x, y, sz, sz);
      if (i == won.size() && tempN > 0) {   // the faint line before the temporary banners
        gr.setColor(new Color(255, 255, 255, 70)); gr.setStroke(new BasicStroke(1f));
        int lx = x - gapLine / 2 - 3; gr.drawLine(lx, y + 2, lx, y + cellH - 2);
      }
      if (i < won.size() + tempN) {
        Slot m = isTemp ? held.get(i - won.size()) : won.get(i);
        if (m.back != null) slotBack(gr, cell, m.back);
        drawFit(gr, m.bannerArt ? vb : m.art, m.scale >= 1 ? cell : shrink(cell, m.scale));
        if (m.corner) drawFit(gr, vb, new Rectangle(cell.x + cell.width / 2, cell.y + cell.height / 2, cell.width / 2, cell.height / 2));
        if (m.hourglass) hourglass(gr, cell);
        if (m.badge != null) badge(gr, m.badge, cell, num, h.numeral());
        if (m.under != null && !m.under.isEmpty()) {
          gr.setColor(new Color(255, 255, 255, 200));
          if (isTemp) fitCentre(gr, small, m.under, x + sz / 2, y + sz, sz + 4);
          else { gr.setFont(small); centre(gr, m.under, x + sz / 2, y + sz + gr.getFontMetrics().getAscent() + 2); }
        }
        at.add(cell); tips.add(m.tip == null ? null : Tip.wrap(m.tip));
      } else {   // a banner still to win
        gr.setColor(new Color(0, 0, 0, 60)); gr.fillRoundRect(cell.x, cell.y, sz, sz, 8, 8);
        gr.setColor(new Color(255, 255, 255, 50));
        gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 4f, 4f }, 0f));
        gr.drawRoundRect(cell.x + 1, cell.y + 1, sz - 3, sz - 3, 8, 8);
        gr.setFont(small); gr.setColor(new Color(255, 255, 255, 70)); centre(gr, String.valueOf(i + 1), x + sz / 2, y + sz / 2 + 4);
      }
    }
  }

  public static Rectangle shrink(Rectangle r, double f) { int w = (int) (r.width * f), h = (int) (r.height * f); return new Rectangle(r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h); }
  /** Draws im as large as fits in r, centred, keeping its shape. */
  public static void drawFit(Graphics2D gr, BufferedImage im, Rectangle r) {
    if (im == null) return;
    double sc = Math.min(r.width / (double) im.getWidth(), r.height / (double) im.getHeight());
    int w = (int) (im.getWidth() * sc), h = (int) (im.getHeight() * sc);
    gr.drawImage(im, r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h, null);
  }
  /**
   * A block lying on the track, as a block laid flat is drawn everywhere (core OneBlockLayout's base block): its face up,
   * its thickness hanging below the near edge and down the right side, so the track shows the block's bottom edge, not
   * its top (Mark, 2 Jan 2027, Medieval issue 231: "The flat-lying blocks (on the banner track) should be displaying their
   * bottom rather than top edges"). {@code art} is the game's standing block picture with its depth drawn up and to the
   * right, {@code depthShare} of its width and height (0: a plain face); the face is its left and lower part. The
   * thickness is {@code thick} of the face's height, in the top face's colour, darker.
   */
  public static void drawLaidFlat(Graphics2D gr, BufferedImage art, Rectangle r, double depthShare, double thick) {
    if (art == null) return;
    int W = art.getWidth(), H = art.getHeight(), fw = Math.max(1, (int) Math.round(W * (1 - depthShare))), fh = Math.max(1, (int) Math.round(H * (1 - depthShare)));
    BufferedImage face = art.getSubimage(0, H - fh, fw, fh);
    Color top = depthShare > 0 ? new Color(art.getRGB(Math.min(W - 1, fw / 2 + (W - fw) / 2), Math.max(0, (H - fh) / 2)), true) : new Color(art.getRGB(fw / 2, H - 2), true);
    if (top.getAlpha() < 128) top = new Color(art.getRGB(fw / 2, H - fh + 2));
    drawLaidFlat(gr, face, top, r, thick);
  }
  /** The same from the block's face alone and its edge colour (a game whose pictures keep the face elsewhere). */
  public static void drawLaidFlat(Graphics2D gr, BufferedImage face, Color top, Rectangle2D r, double thick) {
    if (face == null) return;
    int fw = face.getWidth(), fh = face.getHeight();
    double k = thick, sc = Math.min(r.getWidth() / (fw + fh * k * 0.6), r.getHeight() / (fh * (1 + k)));
    double w = fw * sc, h = fh * sc, t = h * k, x = r.getX() + (r.getWidth() - w - t * 0.6) / 2, y = r.getY() + (r.getHeight() - h - t) / 2;
    Graphics2D g = (Graphics2D) gr.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    java.awt.geom.Path2D.Double near = new java.awt.geom.Path2D.Double(), side = new java.awt.geom.Path2D.Double();
    near.moveTo(x, y + h); near.lineTo(x + w, y + h); near.lineTo(x + w + t * 0.6, y + h + t); near.lineTo(x + t * 0.6, y + h + t); near.closePath();
    side.moveTo(x + w, y); side.lineTo(x + w + t * 0.6, y + t); side.lineTo(x + w + t * 0.6, y + h + t); side.lineTo(x + w, y + h); side.closePath();
    g.setColor(PieceLook.shade(top, 0.62)); g.fill(side);
    g.setColor(PieceLook.shade(top, 0.78)); g.fill(near);
    g.setColor(new Color(0, 0, 0, 90)); g.setStroke(new BasicStroke(0.8f)); g.draw(side); g.draw(near);
    g.drawImage(face, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), null);
    g.dispose();
  }
  public static void slotBack(Graphics2D gr, Rectangle r, Color c) { gr.setColor(c != null ? c : SHADE); gr.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8); }
  /** A unit's strength at r's lower right as the board shows it in the multi-block and Figures views: the small black
   *  disc (core standard "Strength numbers"; Mark, 30 Dec 2026). */
  public static void badge(Graphics2D gr, String t, Rectangle r, Font f) { badge(gr, t, r, f, false); }
  /** The same, as the view in use shows it: numeral = the Labels and One block views, Medieval's numeral at the lower
   *  right of r (Mark, 30 Dec 2026, 17:38: "keep to the other labelling for single label and block displays"). */
  public static void badge(Graphics2D gr, String t, Rectangle r, Font f, boolean numeral) {
    if (numeral) { PieceSizes.numeral(gr, Integer.parseInt(t.trim()), r.getCenterX(), r.getCenterY(), r.width, r.height); return; }
    double d = Math.max(12, gr.getFontMetrics(f).getHeight() * 0.8);
    PieceSizes.strengthDisc(gr, t, r.x + r.width - 0.33 * d, r.y + r.height - 0.5 * d, d);
  }
  public static void hourglass(Graphics2D gr, Rectangle r) {
    int s = Math.max(8, r.width / 5), x = r.x + 3, y = r.y + 3;
    gr.setColor(new Color(240, 200, 90));
    gr.fillPolygon(new Polygon(new int[] { x, x + s, x, x + s }, new int[] { y, y, y + s, y + s }, 4));
  }
  /** Centred under the slot at the largest size down to 8 pt that fits the width, then on more lines (never cut: core
   *  "Wrap, never truncate"). */
  public static void fitCentre(Graphics2D gr, Font f, String t, int cx, int top, int w) {
    Font use = f;
    for (float pt = f.getSize2D(); pt >= 8f && gr.getFontMetrics(use).stringWidth(t) > w; pt -= 0.5f) use = f.deriveFont(pt);
    gr.setFont(use);
    FontMetrics fm = gr.getFontMetrics();
    TextFit.draw(gr, t, cx - w / 2.0, top + fm.getAscent() + 2, w, 0);
  }
  public static void centre(Graphics2D gr, String t, int cx, int y) { gr.drawString(t, cx - gr.getFontMetrics().stringWidth(t) / 2, y); }
}
