package ccue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Function;
import javax.swing.*;

/**
 * Find a copy (once "Buy the game"): the game's GMT boxes, each as its cover, opening its page at GMT Games when clicked (docs/standards.md,
 * "Buy the game"; from CCA UE's {@code Boxes}, Mark 15 Nov 2026; made core for every game with expansions, Mark 20 Nov
 * 2026: "use the same Buy game pop as CCA ... link the box images each to its GMT games page").
 *
 * It knows no game: the game passes each box (its title, its cover and its page) and its strings. The covers are GMT
 * art and stay in the game's own art, never in core. The first box is the base game ("Base Game", never "Core Game").
 * One window at a time ({@link OneWindow}): asking again brings the open one to the front.
 *
 * Where to find a copy (Mark, 20 Nov 2026: "the game is often out of stock ... provide a way into purchasing via
 * boardgameprices, geekmarket and ebay"): a box that names its search text and its BoardGameGeek id has three links under
 * its title, BoardGamePrices (the shops' prices), GeekMarket (copies for sale on BoardGameGeek) and eBay. Links only:
 * nothing is read from any of these sites.
 */
public final class Boxes {
  private Boxes() { }

  /** One box: its title (in the player's language; may hold &lt;br&gt;), its cover (null: an empty frame) and its page at GMT. */
  public static final class Box {
    public final String title, url; public final BufferedImage cover;
    /** The box's name to search the shops for ("Commands & Colors: Napoleonics Expansion #2"), and its BoardGameGeek id
     *  (the number in boardgamegeek.com/boardgame/<id>/...); null and 0: no links under the box. */
    public final String search; public final int bgg;
    /** Every box names its shop search and its BoardGameGeek id, so the three shops show under it (Mark, 2 Jan 2027: a
     *  game's Find a copy had no shop links; standards register findCopy.core, core v0.257.0). The three-part Box is gone. */
    public Box(String title, BufferedImage cover, String url, String search, int bgg) {
      if (search == null || search.trim().isEmpty()) throw new IllegalArgumentException("Find a copy: box '" + title + "' has no shop search name");
      if (bgg <= 0) throw new IllegalArgumentException("Find a copy: box '" + title + "' has no BoardGameGeek id");
      this.title = title; this.cover = cover; this.url = url; this.search = search; this.bgg = bgg;
    }
  }

  /** The shops' prices for {@code q} at BoardGamePrices. */
  public static String pricesUrl(String q) { return "https://" + pricesHost(country()) + "/item/search?search=" + enc(q); }
  /** BoardGamePrices for the player's country (Mark, 20 Nov 2026: "Regionalise the links for ebay and boardgameprices
   *  ... Default to .com for ebay and .eu for boardgameprices"): the UK's and the USA's own sites (both seen working,
   *  20 Nov 2026), everyone else the European one. */
  public static String pricesHost(String cc) {
    switch (cc) { case "GB": return "boardgameprices.co.uk"; case "US": return "boardgameprices.com"; default: return "boardgameprices.eu"; }
  }
  /** The copies for sale on BoardGameGeek's GeekMarket for the game with this BoardGameGeek id (the "x" is the page's
   *  name, which BoardGameGeek fills in itself). */
  public static String geekMarketUrl(int bgg) { return "https://boardgamegeek.com/boardgame/" + bgg + "/x/marketplace/geekmarket"; }
  /** eBay's listings for {@code q}. */
  public static String ebayUrl(String q) { return "https://" + ebayHost(country()) + "/sch/i.html?_nkw=" + enc(plainWords(q)); }
  /** The search's words alone (no "&", "#", ":"…): eBay showed an error page on a first visit with them (Mark, 20 Nov 2026). */
  public static String plainWords(String q) { return q.replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }
  /** eBay's own site for the player's country; www.ebay.com where eBay has none (or the country isn't known). */
  public static String ebayHost(String cc) {
    switch (cc) {
      case "GB": return "www.ebay.co.uk"; case "IE": return "www.ebay.ie"; case "DE": return "www.ebay.de"; case "AT": return "www.ebay.at";
      case "CH": return "www.ebay.ch"; case "FR": return "www.ebay.fr"; case "IT": return "www.ebay.it"; case "ES": return "www.ebay.es";
      case "NL": return "www.ebay.nl"; case "PL": return "www.ebay.pl"; case "CA": return "www.ebay.ca"; case "AU": return "www.ebay.com.au";
      default: return "www.ebay.com";
    }
  }
  /** The player's country (ISO 3166 two letters) from the computer's region setting; "" when it has none.
   *  {@code -Dccue.country=XX} sets it (tests). */
  public static String country() {
    String c = System.getProperty("ccue.country");
    if (c == null) c = java.util.Locale.getDefault(java.util.Locale.Category.FORMAT).getCountry();
    if (c == null || c.isEmpty()) c = java.util.Locale.getDefault().getCountry();
    return c == null ? "" : c.toUpperCase(java.util.Locale.ROOT);
  }
  static String enc(String q) { try { return java.net.URLEncoder.encode(q, "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { return q; } }

  /** The three links under a box (BoardGamePrices, GeekMarket, eBay), in {@code fg}; {@code tip} gives each link's hover
   *  from the site's name. */
  public static JPanel links(Box b, Color fg, Function<String, String> tip) {
    JPanel r = new JPanel(new WrapRows(8, 1)); r.setOpaque(false);
    String[][] l = { { "BoardGamePrices", b.search == null ? null : pricesUrl(b.search) }, { "GeekMarket", b.bgg <= 0 ? null : geekMarketUrl(b.bgg) }, { "eBay", b.search == null ? null : ebayUrl(b.search) } };
    for (String[] x : l) {
      if (x[1] == null) continue;
      JLabel a = new JLabel("<html><u>" + x[0] + "</u></html>"); a.setForeground(fg); a.setFont(a.getFont().deriveFont(10.5f));
      FrontDoor.link(a, x[1], tip == null ? x[0] : tip.apply(x[0])); r.add(a);
    }
    return r;
  }

  /**
   * Centred rows that wrap, and ask for the height of every row they wrap to (CCA, Mark, 22 Nov 2026: with six boxes a
   * row on a 13-inch screen, FlowLayout put eBay on a second line its height left out, so eBay was cut off). The width
   * is the one the panel was last given; when a new width needs a different number of rows, the panel lays out again.
   */
  static final class WrapRows implements LayoutManager {
    final int hgap, vgap; int rowsSeen = 1;
    WrapRows(int hgap, int vgap) { this.hgap = hgap; this.vgap = vgap; }
    @Override public void addLayoutComponent(String n, Component c) { }
    @Override public void removeLayoutComponent(Component c) { }
    /** Each row's components, for a width (0 or less: one row). */
    java.util.List<java.util.List<Component>> rows(Container t, int width) {
      java.util.List<java.util.List<Component>> rows = new java.util.ArrayList<>(); java.util.List<Component> row = new java.util.ArrayList<>(); int w = 0;
      for (Component c : t.getComponents()) {
        if (!c.isVisible()) continue;
        int cw = c.getPreferredSize().width;
        if (!row.isEmpty() && width > 0 && w + hgap + cw > width) { rows.add(row); row = new java.util.ArrayList<>(); w = 0; }
        w += (row.isEmpty() ? 0 : hgap) + cw; row.add(c);
      }
      if (!row.isEmpty()) rows.add(row);
      return rows;
    }
    Dimension size(Container t, int width) {
      Insets in = t.getInsets(); int w = 0, h = 0;
      java.util.List<java.util.List<Component>> rows = rows(t, width - in.left - in.right);
      for (java.util.List<Component> row : rows) {
        int rw = 0, rh = 0; for (Component c : row) { Dimension d = c.getPreferredSize(); rw += (rw == 0 ? 0 : hgap) + d.width; rh = Math.max(rh, d.height); }
        w = Math.max(w, rw); h += (h == 0 ? 0 : vgap) + rh;
      }
      return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
    }
    @Override public Dimension preferredLayoutSize(Container t) {
      Dimension one = size(t, 0); int width = t.getWidth();
      return width > 0 && width < one.width ? new Dimension(width, size(t, width).height) : one;
    }
    @Override public Dimension minimumLayoutSize(Container t) {
      int widest = 0; for (Component c : t.getComponents()) if (c.isVisible()) widest = Math.max(widest, c.getPreferredSize().width);
      return new Dimension(widest + t.getInsets().left + t.getInsets().right, preferredLayoutSize(t).height);
    }
    @Override public void layoutContainer(Container t) {
      Insets in = t.getInsets(); int width = t.getWidth() - in.left - in.right, y = in.top;
      java.util.List<java.util.List<Component>> rows = rows(t, width);
      for (java.util.List<Component> row : rows) {
        int rw = 0, rh = 0; for (Component c : row) { Dimension d = c.getPreferredSize(); rw += (rw == 0 ? 0 : hgap) + d.width; rh = Math.max(rh, d.height); }
        int x = in.left + Math.max(0, (width - rw) / 2);
        for (Component c : row) { Dimension d = c.getPreferredSize(); c.setBounds(x, y + (rh - d.height) / 2, d.width, d.height); x += d.width + hgap; }
        y += rh + vgap;
      }
      if (rows.size() != rowsSeen) { rowsSeen = rows.size(); SwingUtilities.invokeLater(() -> { t.invalidate(); Container p = t.getParent(); if (p instanceof JComponent) ((JComponent) p).revalidate(); else t.revalidate(); }); }
    }
  }

  /** The covers' height in the window, when the screen has room. */
  public static final int COVER_H = 230;
  /** Most boxes in one row; more go on a second row (CCN's eight: two rows of four). */
  public static final int PER_ROW = 6;

  /** Opens a box's page in the player's browser. */
  public static void open(Box b) { open(b.url); }
  /** Opens {@code url} in the browser off the event thread, so the window answers at once; a second click on the same
   *  page within a second is ignored (one press opens one tab). */
  static void open(String url) {
    long now = System.currentTimeMillis();
    synchronized (Boxes.class) { if (url.equals(lastUrl) && now - lastAt < 1000) return; lastUrl = url; lastAt = now; }
    Thread t = new Thread(() -> { try { Desktop.getDesktop().browse(new java.net.URI(url)); } catch (Exception e) { } }, "ccue-open-url");
    t.setDaemon(true); t.start();
  }
  private static String lastUrl; private static long lastAt;

  /** A cover at height {@code h}, with {@code tip} as its hover, opening the box's page when clicked. */
  public static JLabel coverLabel(Box b, int h, String tip) {
    JLabel l = new JLabel();
    if (b.cover != null) {
      int w = Math.max(1, b.cover.getWidth() * h / b.cover.getHeight());
      l.setIcon(SharpIcon.of(b.cover, w, h));   // sharp on a scaled screen
    } else {   // no cover (missing or unreadable): a cover-sized frame, so the title shows once, under it, and the box still opens its page
      l.setPreferredSize(new java.awt.Dimension(h * 3 / 4, h));
      l.setBorder(BorderFactory.createLineBorder(FrontDoor.CREAM.darker(), 1));
    }
    l.setToolTipText(tip);
    l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    Clicks.on(l, () -> open(b));
    return l;
  }

  /** Columns for {@code n} boxes: one row up to {@link #PER_ROW}, else rows as even as they can be. */
  static int columns(int n) { int rows = (n + PER_ROW - 1) / PER_ROW; return Math.max(1, (n + rows - 1) / rows); }

  /**
   * The Buy the game window (modeless), near {@code near}: {@code head} above the covers, each cover with its title
   * under it and {@code tip} (for example "{0}: open its page at GMT Games") as its hover, and a {@code close} button.
   * The covers shrink when the screen cannot hold them.
   */
  public static JDialog show(Component near, String title, String head, String close, Function<Box, String> tip, List<Box> boxes) {
    return show(near, title, head, close, tip, null, boxes);
  }
  /** As above, with {@code linkTip} giving each shop link's hover from the site's name (for example "Copies of this box on
   *  {0}"); the links show under a box that names its search text or its BoardGameGeek id. */
  public static JDialog show(Component near, String title, String head, String close, Function<Box, String> tip, Function<String, String> linkTip, List<Box> boxes) {
    Window open = OneWindow.get("ccue.buy");
    if (open instanceof JDialog) { OneWindow.front("ccue.buy"); return (JDialog) open; }
    Window w = near instanceof Window ? (Window) near : near == null ? null : SwingUtilities.getWindowAncestor(near);
    JDialog d = new JDialog(w, title, Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    JPanel p = new JPanel(new BorderLayout(0, 10)); p.setBackground(FrontDoor.NAVY); p.setBorder(BorderFactory.createEmptyBorder(14, 14, 10, 14));
    JLabel hd = new JLabel(head, SwingConstants.CENTER); hd.setForeground(FrontDoor.CREAM); p.add(hd, BorderLayout.NORTH);
    int cols = columns(boxes.size()), rows = (boxes.size() + cols - 1) / cols;
    Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    int h = Math.max(110, Math.min(COVER_H, (scr.height - 150) / rows - 50));
    JPanel grid = new JPanel(new GridLayout(rows, cols, 12, 12)); grid.setOpaque(false);
    for (Box b : boxes) {
      JPanel c = new JPanel(new BorderLayout(0, 6)); c.setOpaque(false);
      JLabel cov = coverLabel(b, h, tip.apply(b)); cov.setHorizontalAlignment(SwingConstants.CENTER); c.add(cov, BorderLayout.CENTER);
      JLabel t = new JLabel("<html><div style='text-align:center;width:" + Math.max(120, h * 2 / 3) + "px'>" + b.title + "</div></html>", SwingConstants.CENTER);
      t.setForeground(FrontDoor.CREAM); t.setFont(t.getFont().deriveFont(11f));
      if (b.search == null && b.bgg <= 0) c.add(t, BorderLayout.SOUTH);
      else { JPanel u = new JPanel(new BorderLayout(0, 3)); u.setOpaque(false); u.add(t, BorderLayout.CENTER); u.add(links(b, FrontDoor.GOLD, linkTip), BorderLayout.SOUTH); c.add(u, BorderLayout.SOUTH); }
      grid.add(c);
    }
    p.add(grid, BorderLayout.CENTER);
    JButton cl = new ReadableButton(close); cl.addActionListener(e -> d.dispose());
    JPanel s = new JPanel(new FlowLayout(FlowLayout.CENTER)); s.setOpaque(false); s.add(cl); p.add(s, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(w); d.getRootPane().setDefaultButton(cl);
    OneWindow.track("ccue.buy", d); d.setVisible(true);
    return d;
  }
}
