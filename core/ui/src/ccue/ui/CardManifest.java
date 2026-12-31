// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.BiFunction;
import javax.swing.*;
import javax.swing.tree.*;

/**
 * The card manifest (Mark, 31 Dec 2026, of Samurai Battles' first table: "not a spreadsheet but a twisty list in the
 * hierarchy; Deck type (number of cards); card name (number of) - the individual status as per module, so eg. Hidden
 * (grey); In Play (green); Discarded (black); In Hand; Square (for CCN), Courier Rack (for CCN) and so on"). Napoleonics'
 * Classic Vassal Card Manifest (CardWindows.Manifest, 28 Nov 2026) moved into core, with colours.
 *
 * <p>Three levels: each deck ("Command cards (60)"), each card in it ("Order Two Units Center (4)"), and one line per place
 * its copies are, in that place's colour. The game reports only the places this player may already see (their own hand,
 * cards in play or face up, discard piles, a Square or rack they may see), each with its own words and a {@link Role};
 * core works out <b>Hidden</b> itself, as the card's count less every line the player can see, so the draw deck and
 * another player's hand or Square all read Hidden and the list never tells where an unseen card is (core standard on
 * known and unknown cards, 31 Dec 2026). Lines the game marks HIDDEN are ignored for the same reason.
 *
 * <p>The window opens and closes from one button ({@link #toggle}), keeps its place and size, follows the game each second
 * and is rebuilt only when something changed, open twisties kept. Cards are sorted by name in the player's language.
 * Game-neutral: the game supplies the decks, the words of its own places and the window's title.
 */
public final class CardManifest {
  private CardManifest() {}

  /** What a status line is, which sets its colour. SET_ASIDE is any place a game keeps cards apart but in view (a
   *  Square, the Courier Rack, a sideboard): the game names it. */
  public enum Role { IN_HAND, IN_PLAY, SET_ASIDE, DISCARDED, HIDDEN, OTHER }

  /** Copies of one card in one place: its role, the game's words for the place (null: core's word for the role), how many. */
  public static final class Place {
    public final Role role; public final String label; public final int n;
    public Place(Role role, String label, int n) { this.role = Objects.requireNonNull(role); this.label = label; this.n = n; }
  }
  /** One card of a deck: its name in the player's language, how many copies the game plays with, where the seen ones are. */
  public static final class Row {
    public final String name; public final int total; public final List<Place> places;
    public Row(String name, int total, List<Place> places) { this.name = name; this.total = total; this.places = places == null ? Collections.emptyList() : places; }
  }
  /** One deck (Command cards, Dragon cards, Tactician cards...): its title in the player's language and its cards. */
  public static final class Deck {
    public final String title; public final List<Row> rows;
    public Deck(String title, List<Row> rows) { this.title = title; this.rows = rows == null ? Collections.emptyList() : rows; }
    public int count() { int n = 0; for (Row r : rows) n += Math.max(r.total, seen(r)); return n; }
  }
  /** What the game supplies. */
  public interface Host {
    /** The decks now, as this player may see them. Called on the event thread, once a second while the window is open. */
    List<Deck> decks();
    /** A word in the player's language, or null for core's English ({@link #EN}). */
    default String text(String key, Object... args) { return null; }
    /** Who is looking now (a seat, a side, "observer"; any words that change when the viewer does). When it changes the
     *  list is rebuilt at once with every twisty shut, so nothing of the last viewer's list stays on screen. */
    default String viewer() { return ""; }
  }

  /** One line of the list: its words, its role (null for a deck or card line) and its key for keeping twisties open. */
  public static final class Line {
    public final String text, key; public final Role role; public final int level;
    Line(String text, String key, Role role, int level) { this.text = text; this.key = key; this.role = role; this.level = level; }
    @Override public String toString() { return text; }
  }

  /** The copies of a row the player can see (lines the game marked HIDDEN do not count). */
  static int seen(Row r) { int n = 0; for (Place p : r.places) if (p.role != Role.HIDDEN && p.n > 0) n += p.n; return n; }

  /** A row's status lines as shown, Hidden worked out last: {role, words, count}. */
  public static List<Object[]> lines(Host h, Row r) {
    List<Object[]> out = new ArrayList<>();
    for (Place p : r.places) if (p.role != Role.HIDDEN && p.n > 0) out.add(new Object[] { p.role, p.label != null ? p.label : t(h, "ui.manifest." + p.role.name()), p.n });
    int hidden = Math.max(0, r.total - seen(r));
    if (hidden > 0) out.add(new Object[] { Role.HIDDEN, t(h, "ui.manifest.HIDDEN"), hidden });
    return out;
  }

  /** The whole list as lines, in order (decks, their cards sorted by name, each card's places). */
  public static List<Line> build(Host h) {
    List<Line> out = new ArrayList<>();
    java.text.Collator col = java.text.Collator.getInstance();
    for (Deck d : h.decks()) {
      out.add(new Line(t(h, "ui.manifest.count", d.title, d.count()), "/" + d.title, null, 0));
      List<Row> rows = new ArrayList<>(d.rows); rows.sort((a, b) -> col.compare(a.name, b.name));
      for (Row r : rows) {
        if (Math.max(r.total, seen(r)) <= 0) continue;
        String ck = "/" + d.title + "/" + r.name;
        out.add(new Line(t(h, "ui.manifest.count", r.name, Math.max(r.total, seen(r))), ck, null, 1));
        for (Object[] l : lines(h, r)) out.add(new Line(t(h, "ui.manifest.line", l[1], l[2]), ck + "/" + l[1], (Role) l[0], 2));
      }
    }
    return out;
  }

  /** A role's colour, readable on a light window or, when {@code dark}, on a dark one. */
  public static Color colour(Role r, boolean dark) {
    switch (r) {
      case HIDDEN: return dark ? new Color(0xA8A8A8) : new Color(0x7A7A7A);
      case IN_PLAY: return dark ? new Color(0x72D38C) : new Color(0x1D7A3A);
      case DISCARDED: return dark ? new Color(0xF2F2F2) : Color.BLACK;
      case IN_HAND: return dark ? new Color(0x93B6FF) : new Color(0x1F4FA0);
      case SET_ASIDE: return dark ? new Color(0xDDAA66) : new Color(0x8A5A1E);
      default: return dark ? new Color(0xC6B6E6) : new Color(0x5A4A7A);
    }
  }
  static boolean dark(Color bg) { return bg != null && (0.299 * bg.getRed() + 0.587 * bg.getGreen() + 0.114 * bg.getBlue()) < 128; }

  /** The list itself: a tree that follows the host. */
  public static final class View {
    final Host host; final DefaultMutableTreeNode root = new DefaultMutableTreeNode();
    final DefaultTreeModel model = new DefaultTreeModel(root);
    public final JTree tree = new JTree(model); String shown = "";
    public View(Host host) {
      this.host = host; tree.setRootVisible(false); tree.setShowsRootHandles(true); tree.setName("ccue.cardManifest.tree");
      tree.setCellRenderer(new DefaultTreeCellRenderer() {
        @Override public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean exp, boolean leaf, int row, boolean focus) {
          super.getTreeCellRendererComponent(t, value, sel, exp, leaf, row, focus);
          setIcon(null);
          Object o = value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getUserObject() : null;
          if (o instanceof Line) {
            Line l = (Line) o;
            setFont(t.getFont().deriveFont(l.level == 0 ? Font.BOLD : Font.PLAIN));
            if (l.role != null && !sel) setForeground(colour(l.role, dark(t.getBackground())));
          }
          return this;
        }
      });
      tree.setFont(tree.getFont().deriveFont(13f)); tree.setRowHeight(0);
      refresh();
    }
    /** Rebuilt only when something changed; open twisties kept, decks open the first time. */
    String lastViewer;
    public void refresh() {
      String who = String.valueOf(host.viewer());
      boolean newViewer = lastViewer != null && !lastViewer.equals(who);
      lastViewer = who;
      if (newViewer) { shown = ""; root.removeAllChildren(); model.reload(); }   // a new viewer: no open twisty, nothing kept
      List<Line> lines = build(host);
      StringBuilder sig = new StringBuilder(); for (Line l : lines) sig.append(l.level).append(l.role).append(l.text).append('\n');
      if (sig.toString().equals(shown)) return;
      Set<String> openKeys = new HashSet<>();
      for (int i = 0; i < tree.getRowCount(); i++) if (tree.isExpanded(i)) openKeys.add(key(tree.getPathForRow(i)));
      boolean first = shown.isEmpty(); shown = sig.toString();
      root.removeAllChildren();
      DefaultMutableTreeNode deck = null, card = null;
      for (Line l : lines) {
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(l);
        if (l.level == 0) { root.add(n); deck = n; }
        else if (l.level == 1 && deck != null) { deck.add(n); card = n; }
        else if (card != null) card.add(n);
      }
      model.reload();
      for (int i = 0; i < tree.getRowCount(); i++) {
        TreePath tp = tree.getPathForRow(i);
        if ((first && tp.getPathCount() == 2) || openKeys.contains(key(tp))) tree.expandRow(i);
      }
    }
    static String key(TreePath tp) { Object o = ((DefaultMutableTreeNode) tp.getLastPathComponent()).getUserObject(); return o instanceof Line ? ((Line) o).key : String.valueOf(o); }
    /** Every line now, in order: for tests and reports. */
    public List<String> rows() { List<String> out = new ArrayList<>(); for (int i = 0; i < tree.getRowCount(); i++) out.add(String.valueOf(tree.getPathForRow(i).getLastPathComponent())); return out; }
  }

  private static final Map<String, Window> open = new HashMap<>();
  /** The window: opens it, or closes it when it is open (a minimised one comes back instead). It minimises like the chat
   *  window and keeps its place and size ({@link OwnWindow}) under {@code prefsNode} (e.g. "ccsbue/cardManifest"). */
  public static Window toggle(Component near, String title, Host host, String prefsNode) {
    Window was = open.get(prefsNode);
    if (was != null && was.isDisplayable()) {
      if (!was.isShowing() || was instanceof Frame && (((Frame) was).getExtendedState() & Frame.ICONIFIED) != 0) { OwnWindow.front(was); return was; }
      open.remove(prefsNode); was.dispose(); return null;
    }
    View v = new View(host);
    Window owner = near == null ? null : near instanceof Window ? (Window) near : SwingUtilities.getWindowAncestor(near);
    Window win = OwnWindow.make(owner, title);
    win.setName("ccue.cardManifest");
    JPanel cp = new JPanel(new BorderLayout()); cp.add(new JScrollPane(v.tree), BorderLayout.CENTER);
    ((RootPaneContainer) win).setContentPane(cp);
    Rectangle at = owner != null ? owner.getBounds() : new Rectangle(80, 80, 1000, 700);
    OwnWindow.keepPlace(win, prefsNode, new Rectangle(at.x + Math.max(0, at.width - 500), at.y + 120, 460, 600));
    // a quarter-second tick: a change of viewer the game didn't report (refreshAll) is still caught at once
    javax.swing.Timer tick = new javax.swing.Timer(250, e -> v.refresh());
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { tick.stop(); open.remove(prefsNode, win); views.remove(v); } });
    tick.start(); open.put(prefsNode, win); views.add(v);
    win.setVisible(true);
    return win;
  }
  private static final List<View> views = new ArrayList<>();
  /**
   * Every open manifest follows the game now, not at its next tick: call it whenever the viewer changes (pass and play's
   * hand-over, a solo change of side, Choose side, a seat taken or left) and when another game is opened. On the event thread.
   */
  public static void refreshAll() { for (View v : new ArrayList<>(views)) v.refresh(); }
  /** Closes every manifest window (a game closed). */
  public static void closeAll() { for (Window w : new ArrayList<>(open.values())) w.dispose(); open.clear(); }
  /** Whether the window kept under this node is open (also while minimised). */
  public static boolean isOpen(String prefsNode) { Window d = open.get(prefsNode); return d != null && d.isDisplayable(); }

  /**
   * The small button that opens the manifest from the played cards and decks (Mark, 31 Dec 2026: "a small button within
   * the played cards/decks area"): a square button with a list picture and the hover text "Card manifest". The game puts
   * it over its own cards area at a fixed place (it has no layout of its own to change), so nothing moves or resizes.
   * {@code size} is its side in pixels (22 to 28 suits a header row).
   */
  public static ReadableButton button(Host host, int size, Runnable open) {
    ReadableButton b = new ReadableButton(listIcon(Math.max(12, size - 8)));
    b.setName("ccue.cardManifest.button");
    b.setToolTipText(t(host, "ui.manifest.title"));
    b.getAccessibleContext().setAccessibleName(t(host, "ui.manifest.title"));
    b.setMargin(new Insets(0, 0, 0, 0)); b.setFocusable(false);
    Dimension d = new Dimension(size, size); b.setPreferredSize(d); b.setSize(d); b.setMinimumSize(d); b.setMaximumSize(d);
    b.addActionListener(e -> open.run());
    return b;
  }
  /** Three lines with a twisty before each, the list the button opens. */
  static Icon listIcon(int px) {
    return new Icon() {
      public int getIconWidth() { return px; }
      public int getIconHeight() { return px; }
      public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(c != null && c.isEnabled() ? c.getForeground() : Color.GRAY);
        float row = px / 3f, tri = Math.max(3, px * 0.22f), stroke = Math.max(1.5f, px / 9f);
        g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
          float cy = y + row * i + row / 2f, indent = i == 0 ? 0 : tri * 0.9f;
          java.awt.geom.Path2D t = new java.awt.geom.Path2D.Float();
          t.moveTo(x + indent, cy - tri / 2f); t.lineTo(x + indent + tri * 0.8f, cy); t.lineTo(x + indent, cy + tri / 2f); t.closePath();
          g.fill(t);
          g.draw(new java.awt.geom.Line2D.Float(x + indent + tri * 1.3f, cy, x + px - 1, cy));
        }
        g.dispose();
      }
    };
  }

  static String t(Host h, String key, Object... args) {
    String s = h == null ? null : h.text(key, args);
    if (s != null && !s.equals(key)) return s;
    String en = EN.getOrDefault(key, key);
    return args.length == 0 ? en : java.text.MessageFormat.format(en.replace("'", "''"), args);
  }
  /** The manifest's words in English (keys {@code ui.manifest.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.manifest.title", "Card manifest");
    m.put("ui.manifest.count", "{0} ({1})");
    m.put("ui.manifest.line", "{0}: {1}");
    m.put("ui.manifest.IN_HAND", "In hand");
    m.put("ui.manifest.IN_PLAY", "In play");
    m.put("ui.manifest.SET_ASIDE", "Set aside");
    m.put("ui.manifest.DISCARDED", "Discarded");
    m.put("ui.manifest.HIDDEN", "Hidden");
    m.put("ui.manifest.OTHER", "Elsewhere");
    EN = Collections.unmodifiableMap(m);
  }
}
