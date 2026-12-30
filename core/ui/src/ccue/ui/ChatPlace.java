package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;

/**
 * Where the chat sits (docs/standards.md, "Where the chat sits"; Mark, 24 Nov 2026: "I think we need detach and/or
 * placement options", for the board game's pace play style, which is played through the chat). Five places, chosen from
 * two small buttons on the chat's own heading, the game's Preferences, or {@link #setPlace}:
 * <ul>
 * <li>{@link Place#BELOW}: a strip under the battlefield, as before (its height kept);</li>
 * <li>{@link Place#RIGHT}, {@link Place#LEFT}: a full-height column beside it (its width kept);</li>
 * <li>{@link Place#WINDOW}: a window of its own, anywhere, on another screen too (place and size kept); closing it puts
 *     the chat back where it was docked;</li>
 * <li>{@link Place#LINE}: only the line to type in; new lines show as a count on the heading, and a click on the heading
 *     opens the chat where it was docked.</li>
 * </ul>
 * The choice and the sizes are kept on this computer (java.util.prefs, node {@link #prefsNode}), never in VASSAL's
 * settings. While the battlefield is in its own window ({@link BattlefieldWindow}, F6) a docked chat takes the main
 * window's room, and gives it back when the battlefield returns. A line arriving while the chat cannot be seen (folded,
 * or its window minimised or behind) is counted on the heading and in the window's title, and the computer is asked
 * once to draw attention to it.
 * <p>The chat shows <b>only during a game</b> (Mark, 30 Dec 2026): off the battlefield ({@link #offBoard(boolean)}) it is
 * taken out of the window altogether, wherever it sits, and comes back as it was. Minimised
 * ({@link #minimise}), it is put away during a game until the Window menu's Chat or F4 ({@link #show}) brings it back: with
 * the system's own minimise button on its own window ({@link #minimisable}), docked with a button on the heading drawn
 * like it ({@link MinimiseIcon}).
 *
 * <pre>  JComponent root = ChatPlace.install(holder, gm.getChatter(), I18n::t);
 *  controlPanel.add(root, BorderLayout.CENTER);</pre>
 *
 * In core from v0.46.0, from CCN UE's ChatWindow (Corunna, 16 Nov 2026, Nick: "a detachable chat window would be
 * helpful to people with wide shallow screens"). VASSAL's chat panel itself is moved; nothing of VASSAL's is changed, so
 * the chat index and saved chat ({@code ccue.vassal.ChatLog}) carry on. Everything here is Swing work on the event
 * thread and only moves components: nothing slow. No game types and no VASSAL types (the VASSAL side is
 * {@code ccue.vassal.ChatPlaceLink}).
 */
public final class ChatPlace {
  private ChatPlace() {}

  /** The five places. */
  public enum Place { BELOW, RIGHT, LEFT, WINDOW, LINE;
    boolean docked() { return this != WINDOW && this != LINE; }
    static Place of(String s, Place def) { try { return s == null ? def : valueOf(s); } catch (IllegalArgumentException e) { return def; } }
  }

  /** Where the choice and the sizes are kept (java.util.prefs, this computer only): one node per game. */
  public static String prefsNode = "ccue/chatPlace";
  static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node(prefsNode); }

  /** Defaults: the strip under the battlefield as before (58 px of chat plus the heading), a 300 px column. */
  public static final int BELOW_DEFAULT = 80, SIDE_DEFAULT = 300, MIN_GAME_W = 300, MIN_GAME_H = 160;

  /** Told after every change of place (a game's Preferences entry follows it). */
  public static Consumer<Place> onChange;

  // ------------------------------------------------------------------------------------------------ English

  /** The English for each key, used when the game has no text for it yet. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.chat.heading", "Chat" },
      { "ui.chat.new", "{0} new" },
      { "ui.chat.title", "Chat" },
      { "ui.chat.titleNew", "Chat ({0} new)" },
      { "ui.chat.place", "Where the chat sits" },
      { "ui.chat.placeTip", "Choose where the chat sits. Kept on this computer. F4 goes to the line to type in." },
      { "ui.chat.place.BELOW", "Below the battlefield" },
      { "ui.chat.place.RIGHT", "On the right" },
      { "ui.chat.place.LEFT", "On the left" },
      { "ui.chat.place.WINDOW", "In its own window" },
      { "ui.chat.place.LINE", "Typing line only" },
      { "ui.chat.detach", "Chat in its own window" },
      { "ui.chat.detachTip", "The chat in a window you can put anywhere, on another screen too. Close it to put the chat back." },
      { "ui.chat.dock", "Back into the main window" },
      { "ui.chat.unfoldTip", "Show the chat" },
      { "ui.chat.minimiseTip", "Minimise the chat. Window › Chat, or F4, brings it back." },
      { "ui.chat.menu", "Chat" },
      { "ui.chat.menuTip", "Show the chat, ready to type in, wherever it sits (F4)" },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }
  static Strings text = (k, a) -> k;
  /** The game's text for a key, or the English. */
  public static String t(String key, Object... args) {
    String v = null;
    try { v = text.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : MessageFormat.format(en, args);
  }

  // ------------------------------------------------------------------------------------------------ state

  static JPanel root;          // what the game puts in its window, in place of the game holder
  static JComponent game;      // the game's holder
  static JComponent chat;      // VASSAL's chat panel
  static JPanel box;           // heading + chat
  static JPanel heading;
  static JLabel title, badge;
  static JButton placeButton, detachButton, minimiseButton;
  static JScrollPane lines;    // the chat's own scroll pane (hidden for LINE)
  static JTextField input;     // the chat's typing line
  static JSplitPane split;
  static Window win;           // the chat's own window: a dialog on the Mac, a frame elsewhere (minimisable)
  static Place place = Place.BELOW;
  static boolean away;         // the battlefield is in its own window
  static boolean offBoard;     // no battlefield showing: no chat
  static boolean minimised;    // put away by the player, kept on this computer
  static boolean adjusting;    // the divider is being set by this class, not dragged
  static int unread;

  public static boolean installed() { return root != null; }
  public static Place place() { return place; }
  public static boolean isWindowOpen() { return win != null && win.isDisplayable(); }
  /** The component that holds the chat and its heading (tests). */
  static JPanel box() { return box; }
  public static int unread() { return unread; }

  /**
   * Takes the game's holder and VASSAL's chat panel and gives back the component to put in the window in their place,
   * with the chat where the player last chose. {@code chat} null: the game holder alone, as before.
   */
  public static JComponent install(JComponent gameHolder, JComponent chatPanel, Strings s) {
    if (s != null) text = s;
    if (root != null) return root;
    game = gameHolder; chat = chatPanel;
    root = new JPanel(new BorderLayout());
    root.setName("ccue.chatPlace");
    if (chat == null) { root.add(game, BorderLayout.CENTER); return root; }
    if (chat.getParent() != null) { Container p = chat.getParent(); p.remove(chat); p.revalidate(); }
    chat.setMinimumSize(new Dimension(100, 0));
    chat.setPreferredSize(null);
    lines = findScroll(chat);
    input = find(chat, JTextField.class);
    box = new JPanel(new BorderLayout()) {
      @Override public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        if (effective() == Place.LINE) { int h = heading.getPreferredSize().height + (input != null ? input.getPreferredSize().height + 6 : 24); return new Dimension(d.width, h); }
        return d;
      }
    };
    box.setName("ccue.chatBox");
    box.setMinimumSize(new Dimension(100, 0));
    buildHeading();
    box.add(heading, BorderLayout.NORTH);
    box.add(chat, BorderLayout.CENTER);
    watchLines();
    place = Place.of(prefs().get("place", null), Place.BELOW);
    minimised = prefs().getBoolean("minimised", false);
    layout();
    return root;
  }

  private static void buildHeading() {
    heading = new JPanel(new BorderLayout(4, 0));
    heading.setName("ccue.chatHeading");
    heading.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, UIManager.getColor("Separator.foreground") != null ? UIManager.getColor("Separator.foreground") : Color.LIGHT_GRAY), BorderFactory.createEmptyBorder(0, 6, 0, 2)));
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); left.setOpaque(false);
    title = new JLabel(t("ui.chat.heading"));
    title.setFont(title.getFont().deriveFont(Font.BOLD, Math.max(10f, title.getFont().getSize2D() - 1.5f)));
    badge = new JLabel();
    badge.setName("ccue.chatBadge");
    badge.setOpaque(true); badge.setBackground(new Color(0x8a2f24)); badge.setForeground(Color.WHITE);
    badge.setFont(badge.getFont().deriveFont(Font.BOLD, Math.max(9f, badge.getFont().getSize2D() - 2.5f)));
    badge.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 5));
    badge.setVisible(false);
    left.add(title); left.add(badge);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0)); right.setOpaque(false);
    placeButton = small("⇄", t("ui.chat.placeTip"));   // ⇄
    placeButton.setName("ccue.chatPlaceButton");
    placeButton.addActionListener(e -> menu().show(placeButton, 0, placeButton.getHeight()));
    detachButton = small("⧉", t("ui.chat.detachTip"));   // ⧉
    detachButton.setName("ccue.chatDetachButton");
    detachButton.addActionListener(e -> setPlace(place == Place.WINDOW ? lastDock() : Place.WINDOW));
    minimiseButton = small("", t("ui.chat.minimiseTip"));   // put away, as a window's own minimise button does
    minimiseButton.setIcon(new MinimiseIcon(LosThread.MAC));
    if (LosThread.MAC) { minimiseButton.setContentAreaFilled(false); minimiseButton.setBorderPainted(false); minimiseButton.setOpaque(false); }
    minimiseButton.getAccessibleContext().setAccessibleName(t("ui.chat.minimiseTip"));
    minimiseButton.setName("ccue.chatMinimiseButton");
    minimiseButton.addActionListener(e -> minimise(true));
    right.add(placeButton); right.add(detachButton); right.add(minimiseButton);
    heading.add(left, BorderLayout.CENTER); heading.add(right, BorderLayout.EAST);
    MouseAdapter unfold = new MouseAdapter() {
      @Override public void mouseClicked(MouseEvent e) { if (place == Place.LINE && !away) setPlace(lastDock()); }
    };
    heading.addMouseListener(unfold); left.addMouseListener(unfold); title.addMouseListener(unfold); badge.addMouseListener(unfold);
  }

  private static JButton small(String glyph, String tip) {
    JButton b = new ReadableButton(glyph);
    b.setToolTipText(tip);
    b.setMargin(new Insets(0, 4, 0, 4));
    b.setFocusable(false);
    b.setFont(b.getFont().deriveFont(Math.max(10f, b.getFont().getSize2D() - 1f)));
    b.putClientProperty("JButton.buttonType", "square");   // the Mac's look: small and square
    return b;
  }

  /**
   * The minimise control of the player's own system (Mark, 30 Dec 2026: "i hope you mean the standard window minimise
   * button ?"), for the docked chat, which has no title bar: the Mac's yellow disc with its dash, elsewhere the low bar.
   */
  static final class MinimiseIcon implements Icon {
    final boolean mac;
    MinimiseIcon(boolean mac) { this.mac = mac; }
    @Override public int getIconWidth() { return 13; }
    @Override public int getIconHeight() { return 13; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.translate(x, y);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (mac) {
          g.setColor(new Color(0xd89e24)); g.fill(new java.awt.geom.Ellipse2D.Double(0.5, 0.5, 12, 12));
          g.setColor(new Color(0xfebc2e)); g.fill(new java.awt.geom.Ellipse2D.Double(1, 1, 11, 11));
          g.setColor(new Color(0x7a4a00)); g.fill(new java.awt.geom.RoundRectangle2D.Double(3.25, 5.75, 6.5, 1.5, 1, 1));
        } else {
          g.setColor(c != null && c.getForeground() != null ? c.getForeground() : Color.BLACK);
          g.fill(new java.awt.geom.Rectangle2D.Double(1.5, 9, 10, 1.5));
        }
      } finally { g.dispose(); }
    }
  }

  /** The placement menu: the five places, the current one ticked. Also for a game's More… menu ({@link #menuItems}). */
  public static JPopupMenu menu() {
    JPopupMenu m = new JPopupMenu();
    for (JMenuItem i : menuItems()) m.add(i);
    return m;
  }
  /** The five places as menu items, the current one ticked. */
  public static JMenuItem[] menuItems() {
    ButtonGroup g = new ButtonGroup();
    JMenuItem[] out = new JMenuItem[Place.values().length];
    int i = 0;
    for (Place p : Place.values()) {
      JRadioButtonMenuItem it = new JRadioButtonMenuItem(t("ui.chat.place." + p.name()), p == place);
      it.addActionListener(e -> { setPlace(p); minimise(false); });   // a place chosen is a chat wanted
      g.add(it); out[i++] = it;
    }
    return out;
  }
  /** A "Where the chat sits" submenu for a game's More… menu. */
  public static JMenu submenu() {
    JMenu m = new JMenu(t("ui.chat.place"));
    m.setToolTipText(t("ui.chat.placeTip"));
    for (JMenuItem i : menuItems()) m.add(i);
    return m;
  }

  // ------------------------------------------------------------------------------------------------ placing

  /** The player's choice: placed now and kept on this computer. */
  public static void setPlace(Place p) {
    if (p == null) return;
    if (root == null || box == null) { place = p; prefs().put("place", p.name()); return; }
    if (p == place && (p != Place.WINDOW || isWindowOpen())) return;
    if (place.docked()) prefs().put("dock", place.name());
    place = p;
    prefs().put("place", p.name());
    prefs().putBoolean("chosen", true);
    layout();
    if (onChange != null) try { onChange.accept(p); } catch (RuntimeException ignored) { }
  }

  /**
   * A place the game suggests (the Quick setup's board game's pace: {@link Place#RIGHT}): taken only if the player has
   * never chosen one. Returns whether it was taken.
   */
  public static boolean suggest(Place p) {
    if (p == null || prefs().getBoolean("chosen", false)) return false;
    setPlace(p);
    prefs().putBoolean("chosen", false);   // still the game's suggestion, not the player's choice
    return true;
  }

  /** The chat's layout on this screen arrangement as one line (place, dock, the sizes below and beside, the window's
   *  bounds), for {@link ScreenLayouts}; {@link #restoreLayout} puts it back. */
  public static String layoutState() {
    java.util.prefs.Preferences q = prefs();
    String[] k = { "dock", "below", "side", "x", "y", "w", "h" };
    StringBuilder b = new StringBuilder(place.name());
    for (String key : k) b.append(';').append(q.get(key, ""));
    return b.toString();
  }
  public static void restoreLayout(String s) {
    if (s == null || s.isEmpty()) return;
    String[] v = s.split(";", -1);
    String[] k = { "dock", "below", "side", "x", "y", "w", "h" };
    java.util.prefs.Preferences q = prefs();
    for (int i = 0; i < k.length && i + 1 < v.length; i++) if (!v[i + 1].isEmpty()) q.put(k[i], v[i + 1]);
    Place np = Place.of(v[0], place);
    q.put("place", np.name()); q.putBoolean("chosen", true);
    if (root == null || box == null) { place = np; return; }
    if (isWindowOpen()) closeWindow();   // reopened at the kept bounds if it is still to be a window
    place = np;
    layout();
    if (onChange != null) try { onChange.accept(np); } catch (RuntimeException ignored) { }
  }

  /** Where the chat goes back to from its window or the typing line: the last docked place (below at first). */
  static Place lastDock() { Place d = Place.of(prefs().get("dock", null), Place.BELOW); return d.docked() ? d : Place.BELOW; }

  /** The place shown now: while the battlefield is away, the typing line opens out below. */
  static Place effective() { return away && place == Place.LINE ? Place.BELOW : place; }

  /** Whether the chat has a place on the screen now: on the battlefield, and not minimised. */
  static boolean shown() { return !offBoard && !minimised; }
  public static boolean minimised() { return minimised; }

  /**
   * Puts the chat away (true), docked or in its own window, the battlefield taking its room, or brings it back where it
   * was (Mark, 30 Dec 2026: "provide a minimise option whereby the chat window is dismissed but can be recovered from
   * the Window menu"). Kept on this computer; new lines are counted on the Window menu's Chat entry meanwhile. Going
   * online brings it back ({@link #openAtLeast}), so an opponent's words are not missed.
   */
  public static void minimise(boolean on) {
    if (on == minimised) return;
    minimised = on;
    prefs().putBoolean("minimised", on);
    layout();
  }

  /**
   * Off the battlefield (true: Start Screen, scenario browser) or on it. There is no chat off it (Mark, 13 and 30 Dec
   * 2026: "only display during a game"): it leaves the window, or its own window closes, and comes back as it was; the
   * Window menu's Chat is greyed and {@link #show} does nothing. The game calls it as it changes screens, from any
   * thread; it hides nothing of the chat's itself.
   */
  public static void offBoard(boolean off) {
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(() -> offBoard(off)); return; }
    if (off == offBoard) return;
    offBoard = off;
    layout();
  }

  /** Lays the window out for the place now. */
  static void layout() {
    if (root == null || box == null) return;
    Place p = effective();
    if ((p != Place.WINDOW || !shown()) && isWindowOpen()) closeWindow();
    if (split != null) { split.removeAll(); split = null; }
    if (box.getParent() != null && box.getParent() != root) { Container c = box.getParent(); c.remove(box); c.revalidate(); c.repaint(); }
    root.removeAll();
    if (!shown()) {   // the game alone; the chat goes on taking lines, out of the window
      root.add(game, BorderLayout.CENTER);
      root.revalidate(); root.repaint();
      return;
    }
    if (lines != null) lines.setVisible(p != Place.LINE);
    placeButton.setVisible(p != Place.WINDOW);
    minimiseButton.setVisible(p != Place.WINDOW);   // its own window has the system's
    detachButton.setText(p == Place.WINDOW ? "⇲" : "⧉");   // ⇲ back, ⧉ out
    detachButton.setToolTipText(t(p == Place.WINDOW ? "ui.chat.dock" : "ui.chat.detachTip"));
    heading.setCursor(p == Place.LINE ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
    heading.setToolTipText(p == Place.LINE ? t("ui.chat.unfoldTip") : null);
    switch (p) {
      case WINDOW:
        root.add(game, BorderLayout.CENTER);
        openWindow();
        break;
      case LINE:
        root.add(game, BorderLayout.CENTER);
        root.add(box, BorderLayout.SOUTH);
        break;
      default: {
        boolean below = p == Place.BELOW;
        split = below ? new JSplitPane(JSplitPane.VERTICAL_SPLIT, game, box)
            : p == Place.RIGHT ? new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, game, box) : new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, box, game);
        split.setName("ccue.chatSplit");
        split.setResizeWeight(p == Place.LEFT ? 0.0 : 1.0);
        split.setOneTouchExpandable(true); split.setBorder(null); split.setContinuousLayout(true);
        split.setMinimumSize(new Dimension(300, 200));
        final JSplitPane sp = split;
        sp.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> { if (!adjusting && !away && sp == split) saveSize(sp); });
        root.add(sp, BorderLayout.CENTER);
        whenSized(sp, () -> applySize(sp));
      }
    }
    root.revalidate(); root.repaint();
    if (p != Place.LINE) clearUnread();
  }

  static int chatSize(JSplitPane sp) {
    int loc = sp.getDividerLocation(), ds = sp.getDividerSize();
    boolean v = sp.getOrientation() == JSplitPane.VERTICAL_SPLIT;
    int total = v ? sp.getHeight() : sp.getWidth();
    if (sp.getLeftComponent() == box) return loc;
    return total - ds - loc;
  }
  static final String PLACED = "ccue.chatPlaced";
  static void saveSize(JSplitPane sp) {
    if (sp.getClientProperty(PLACED) == null) return;   // the split pane's own first layout, not the player
    if (!sp.isShowing() || (sp.getOrientation() == JSplitPane.VERTICAL_SPLIT ? sp.getHeight() : sp.getWidth()) <= 0) return;
    int c = chatSize(sp);
    if (c < 8) return;   // collapsed with the little arrows: the size to come back to stays
    prefs().putInt(sp.getOrientation() == JSplitPane.VERTICAL_SPLIT ? "below" : "side", c);
  }
  /** Sets the divider for a chat of this size (or, with the battlefield away, for the most room the game can give). */
  static void applySize(JSplitPane sp) { applySize(sp, 2); }
  /** tries: the split pane's own first layout can put its divider back to the preferred sizes; set again if it did. */
  static void applySize(JSplitPane sp, int tries) {
    if (sp != split) return;
    boolean v = sp.getOrientation() == JSplitPane.VERTICAL_SPLIT;
    int total = v ? sp.getHeight() : sp.getWidth(), ds = sp.getDividerSize();
    int want;
    if (away) want = total - ds - (v ? MIN_GAME_H : MIN_GAME_W);
    else want = v ? prefs().getInt("below", BELOW_DEFAULT) : prefs().getInt("side", SIDE_DEFAULT);
    want = Math.max(40, Math.min(want, total - ds - (v ? 120 : 200)));
    adjusting = true;
    try { sp.setDividerLocation(sp.getLeftComponent() == box ? want : total - ds - want); }
    finally { adjusting = false; }
    final int w = want;
    SwingUtilities.invokeLater(() -> {
      if (sp != split) return;
      if (tries > 0 && Math.abs(chatSize(sp) - w) > 2) applySize(sp, tries - 1);
      else sp.putClientProperty(PLACED, Boolean.TRUE);   // from now on a moved divider is the player's
    });
  }
  private static void whenSized(JComponent c, Runnable r) {
    if (c.getWidth() > 0 && c.getHeight() > 0) { SwingUtilities.invokeLater(r); return; }
    c.addComponentListener(new ComponentAdapter() {
      @Override public void componentResized(ComponentEvent e) {
        if (c.getWidth() <= 0 || c.getHeight() <= 0) return;
        c.removeComponentListener(this);
        SwingUtilities.invokeLater(r);
      }
    });
  }

  /**
   * Opens a docked chat strip to at least h pixels (going online: the old openChat). Beside the battlefield, in its own
   * window or folded to the typing line, nothing changes: the player chose that.
   */
  public static void openAtLeast(int h) {
    if (!shown()) {   // not in the window now: the strip comes back at least this high; minimised, it comes back now
      if (place == Place.BELOW && prefs().getInt("below", BELOW_DEFAULT) < h) prefs().putInt("below", h);
      minimise(false);
      return;
    }
    if (split == null || effective() != Place.BELOW || away) return;
    if (chatSize(split) >= h) return;
    int total = split.getHeight() - split.getDividerSize();
    if (total - h < 200) return;
    adjusting = true;
    try { split.setDividerLocation(total - h); } finally { adjusting = false; }
    prefs().putInt("below", h);
  }

  /**
   * The battlefield went to its own window (true) or came back (false): a docked chat takes the main window's room,
   * then gives it back. Called by {@link BattlefieldWindow}.
   */
  public static void gameAway(boolean on) {
    if (on == away) return;
    away = on;
    if (root == null || box == null) return;
    boolean relayout = place == Place.LINE;   // the typing line opens out while the battlefield is away
    if (relayout) layout();
    else if (split != null) { final JSplitPane sp = split; whenSized(sp, () -> applySize(sp)); }
  }

  /** F4 (the game binds it): the chat shown, ready to type in ({@link #show}). */
  public static void focus() { show(); }

  /** Whether the chat can be shown now: installed, and on the battlefield. */
  public static boolean available() { return root != null && input != null && !offBoard; }
  /** The chat's least open size, docked, below or beside: a thin strip is opened out to at least this. */
  public static final int SHOWN_MIN = 60;

  /**
   * The chat plainly in view and ready to type in, wherever it sits (Mark, 29 Dec 2026: "how am i supposed to bring up
   * the chat window these days, it is generally missing"): the main window brought forward; folded to the typing line,
   * opened out where it was last docked; docked but squeezed to a thin strip (or collapsed with the divider's arrows),
   * opened to the size the player last gave it, at least {@link #SHOWN_MIN}; in its own window, that window opened (if
   * closed) and brought to the front; minimised, back where it was. Then the typing line takes the keys. The Window
   * menu's Chat entry and F4 both do this. Returns false where there is no chat (not installed, or off the battlefield).
   */
  public static boolean show() {
    if (!available()) return false;
    Window main = SwingUtilities.getWindowAncestor(root);
    if (main != null) WindowFront.bring(main);
    minimise(false);
    if (place == Place.LINE && !away) setPlace(lastDock());
    if (effective() == Place.WINDOW) {
      if (!isWindowOpen()) layout();
      if (win != null) WindowFront.bring(win);
    } else if (split != null) {
      final JSplitPane sp = split;
      Runnable open = () -> {
        if (sp != split || chatSize(sp) >= SHOWN_MIN) return;
        boolean v = sp.getOrientation() == JSplitPane.VERTICAL_SPLIT;
        int total = v ? sp.getHeight() : sp.getWidth(), ds = sp.getDividerSize();
        int want = Math.max(SHOWN_MIN, v ? prefs().getInt("below", BELOW_DEFAULT) : prefs().getInt("side", SIDE_DEFAULT));
        want = Math.max(40, Math.min(want, total - ds - (v ? 120 : 200)));
        sp.setDividerLocation(sp.getLeftComponent() == box ? want : total - ds - want);   // the player's own act: kept as their size
      };
      if (sp.getWidth() > 0 && sp.getHeight() > 0) open.run(); else whenSized(sp, open);
    }
    root.revalidate(); root.repaint();
    clearUnread();
    if (input != null) { input.requestFocusInWindow(); SwingUtilities.invokeLater(() -> { if (input != null) input.requestFocusInWindow(); }); }
    return true;
  }
  /** Brings a window forward, un-minimising it (or its owner). */
  static final class WindowFront {
    static void bring(Window w) {
      Window f = w instanceof Frame ? w : w.getOwner();
      if (f instanceof Frame && (((Frame) f).getExtendedState() & Frame.ICONIFIED) != 0) ((Frame) f).setExtendedState(((Frame) f).getExtendedState() & ~Frame.ICONIFIED);
      w.setVisible(true); w.toFront();
    }
  }

  // ------------------------------------------------------------------------------------------------ the window

  /**
   * The chat's own window, with the system's own minimise button (Mark, 30 Dec 2026). On the Mac a dialog of the main
   * window, as it always was, so it stays in front of it and keeps the menu bar: the Mac gives a dialog the yellow button
   * when its root pane asks (Window.minimizable). Elsewhere a dialog cannot have one, so it is a frame that behaves as the
   * dialog did ({@link #follow}).
   */
  static Window minimisable(Window owner, boolean mac) {
    if (mac) {
      JDialog d = new JDialog(owner, t("ui.chat.title"));
      d.setModalityType(Dialog.ModalityType.MODELESS);
      d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      d.getRootPane().putClientProperty("Window.minimizable", Boolean.TRUE);
      return d;
    }
    JFrame f = new JFrame(t("ui.chat.title"));
    if (owner != null) f.setIconImages(owner.getIconImages());
    f.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    if (owner != null) follow(owner, f);
    return f;
  }
  /** The frame w in front of owner, away while owner is minimised, gone with it: what a dialog of owner's does by itself. */
  private static void follow(Window owner, Window w) {
    WindowAdapter a = new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) {
        if (win != w || !w.isShowing()) return;
        w.setAutoRequestFocus(false);   // in front, the keys staying with the main window
        try { w.toFront(); } finally { w.setAutoRequestFocus(true); }
      }
      @Override public void windowIconified(WindowEvent e) { if (win == w) w.setVisible(false); }
      @Override public void windowDeiconified(WindowEvent e) {
        if (win != w || w.isShowing()) return;
        w.setAutoRequestFocus(false);
        if (w instanceof Frame) ((Frame) w).setExtendedState(Frame.NORMAL);
        try { w.setVisible(true); } finally { w.setAutoRequestFocus(true); }
      }
      @Override public void windowClosed(WindowEvent e) { if (win == w) closeWindow(); }
    };
    owner.addWindowListener(a);
    w.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { owner.removeWindowListener(a); } });
  }
  static void setTitle(Window w, String s) { if (w instanceof Frame) ((Frame) w).setTitle(s); else if (w instanceof Dialog) ((Dialog) w).setTitle(s); }

  /** How long after the chat's window is minimised to see whether the main one was too (all windows minimised at once). */
  static final int ALL_MS = 200;

  static void openWindow() {
    if (isWindowOpen()) { win.toFront(); return; }
    Window owner = SwingUtilities.getWindowAncestor(root);
    win = minimisable(owner, LosThread.MAC);
    win.setName("ccue.chatWindow");
    ((RootPaneContainer) win).getContentPane().add(box, BorderLayout.CENTER);
    java.util.prefs.Preferences p = prefs();
    Rectangle at = owner != null ? owner.getBounds() : new Rectangle(80, 80, 1000, 700);
    Rectangle b = new Rectangle(p.getInt("x", at.x + at.width - 440), p.getInt("y", at.y + 80), Math.max(260, p.getInt("w", 420)), Math.max(160, p.getInt("h", 480)));
    if (!onScreen(b)) b.setLocation(at.x + Math.max(0, at.width - b.width - 40), at.y + 80);
    win.setBounds(b);
    final Window w = win;
    w.addComponentListener(new ComponentAdapter() {
      void save() {
        if (!w.isShowing() || w instanceof Frame && ((Frame) w).getExtendedState() != Frame.NORMAL) return;
        Rectangle r = w.getBounds();
        if (r.x <= -30000 || r.y <= -30000) return;   // where Windows puts a minimised window
        java.util.prefs.Preferences q = prefs(); q.putInt("x", r.x); q.putInt("y", r.y); q.putInt("w", r.width); q.putInt("h", r.height);
      }
      @Override public void componentMoved(ComponentEvent e) { save(); }
      @Override public void componentResized(ComponentEvent e) { save(); }
    });
    w.addWindowListener(new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) { clearUnread(); }
      @Override public void windowIconified(WindowEvent e) {   // the system's minimise button does what ours does
        Timer later = new Timer(ALL_MS, x -> {   // unless every window went at once: then it comes back with the main one
          if (win != w || owner instanceof Frame && (((Frame) owner).getExtendedState() & Frame.ICONIFIED) != 0) return;
          minimise(true);
        });
        later.setRepeats(false); later.start();
      }
      @Override public void windowClosed(WindowEvent e) {
        if (win != w) return;   // closed by layout() for another place
        win = null;
        if (place == Place.WINDOW) setPlace(lastDock());   // closed by the player: back where it was docked
      }
    });
    w.setVisible(true);
  }
  static void closeWindow() {
    Window w = win; win = null;
    if (w != null) { ((RootPaneContainer) w).getContentPane().remove(box); w.dispose(); }
  }
  static boolean onScreen(Rectangle b) {
    try {
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle s = d.getDefaultConfiguration().getBounds();
        Rectangle i = s.intersection(b);
        if (i.width >= 120 && i.height >= 60) return true;
      }
    } catch (HeadlessException | Error e) { return true; }
    return false;
  }

  // ------------------------------------------------------------------------------------------------ new lines

  /** Whether the player can see the chat's lines now. */
  static boolean seen() {
    if (!shown()) return false;
    Place p = effective();
    if (p == Place.LINE) return false;
    if (p == Place.WINDOW) return win != null && win.isShowing() && win.isActive();
    return lines == null || lines.isShowing();
  }
  private static boolean countQueued; private static int pending;
  private static void watchLines() {
    JTextPane pane = find(chat, JTextPane.class);
    Document d = pane != null ? pane.getDocument() : null;
    if (d == null) return;
    d.addDocumentListener(new DocumentListener() {
      @Override public void insertUpdate(DocumentEvent e) {
        int n = 0;
        try {
          String s = e.getDocument().getText(e.getOffset(), Math.min(e.getLength(), 4000));   // only what came in
          if (s.trim().isEmpty()) return;
          for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') n++;
        } catch (BadLocationException ex) { return; }
        pending += Math.max(1, n);
        if (countQueued) return;
        countQueued = true;
        SwingUtilities.invokeLater(() -> { countQueued = false; int k = pending; pending = 0; arrived(Math.min(k, 99)); });
      }
      @Override public void removeUpdate(DocumentEvent e) { }
      @Override public void changedUpdate(DocumentEvent e) { }
    });
  }
  /** Lines came in: counted while the chat cannot be seen. */
  static void arrived(int n) {
    if (n <= 0 || offBoard || seen()) return;
    boolean first = unread == 0;
    unread = Math.min(999, unread + n);
    showUnread();
    if (first) attention();
  }
  static void clearUnread() { if (unread == 0) return; unread = 0; showUnread(); }
  static void showUnread() {
    if (badge != null) { badge.setText(t("ui.chat.new", unread)); badge.setVisible(unread > 0); }
    if (win != null) setTitle(win, unread > 0 ? t("ui.chat.titleNew", unread) : t("ui.chat.title"));
  }
  /** Once, as the first unseen line comes in: the Dock or taskbar marks the window (no sound of ours). */
  static void attention() {
    try {
      Window w = win != null ? win : SwingUtilities.getWindowAncestor(root);
      if (w == null || w.isActive() || !Taskbar.isTaskbarSupported()) return;
      Taskbar tb = Taskbar.getTaskbar();
      if (tb.isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW)) tb.requestWindowUserAttention(w);
      else if (tb.isSupported(Taskbar.Feature.USER_ATTENTION)) tb.requestUserAttention(true, false);
    } catch (RuntimeException | Error ignored) { }
  }

  // ------------------------------------------------------------------------------------------------ finding VASSAL's parts

  static <T extends Component> T find(Container c, Class<T> type) {
    if (c == null) return null;
    for (Component k : c.getComponents()) {
      if (type.isInstance(k)) return type.cast(k);
      if (k instanceof Container) { T t = find((Container) k, type); if (t != null) return t; }
    }
    return null;
  }
  static JScrollPane findScroll(Container c) {
    JTextPane p = find(c, JTextPane.class);
    Component s = p == null ? null : SwingUtilities.getAncestorOfClass(JScrollPane.class, p);
    return s instanceof JScrollPane ? (JScrollPane) s : find(c, JScrollPane.class);
  }

  /** Forgets everything (tests). */
  static void reset() {
    closeWindow();
    root = null; game = null; chat = null; box = null; heading = null; split = null; lines = null; input = null;
    place = Place.BELOW; away = false; unread = 0; pending = 0; countQueued = false; onChange = null; offBoard = false; minimised = false;
  }
}
