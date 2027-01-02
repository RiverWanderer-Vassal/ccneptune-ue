// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.prefs.Preferences;
import javax.swing.*;

/**
 * The hand's place on the screen and its window of its own, one piece of code for every game (Mark, 1 Jan 2027: "do make
 * the hand window / panel handling absolutely core for CCUE"), from Napoleonics' hand window. The game gives only its
 * cards (the component that draws them), its colours and its words; this class does the rest:
 * <ul>
 * <li><b>The layouts</b> ({@link #layout}): Auto, above the battlefield (the band), a column down the left, rows (or a
 * row) along the battlefield, and the window; Auto takes the band on wide maps and the column on the standard one.</li>
 * <li><b>The window</b>: opened from the detach button on the hand's strip ({@link HandDock#place},
 * {@link HandDock#paintButton}, {@link #click}) or a menu; normal title bar and buttons, minimisable ({@link HandDock#window});
 * its title names whose hand it is and a band of that army's colour runs inside its edge ({@link HandWindow}), changing
 * as the hand shown switches between two hands ({@link #refresh}). Closing it only closes it: the hand stays out of the
 * strip ({@link #away}), and the hand icon with the card count brings it back, closed or minimised ({@link #open}; Mark,
 * 1 Jan 2027: "do not re-dock the hand when closing it"); it comes back by itself when a prompt needs one of its cards
 * ({@link #cardNeeded}). Shift-drag docks it.</li>
 * <li><b>Its place and size</b>, kept on this computer: the place always, the size only when the player set it (the size
 * the module chose to fit the cards is never saved over his; Napoleonics, #ccnue, 28 Dec 2026), so a window the player
 * never sized fits its cards as it opens ({@link Host#need}; Mark, 1 Dec 2026: "why all the waster space when the default
 * hand window pops up ?"). Whether the hand was out is kept too, and it comes out again with the next game ({@link #sync}).</li>
 * <li><b>Docking with Shift</b> ({@link HandDock.Docker}), and the zone lit meanwhile ({@link #paintHint}).</li>
 * <li><b>Back from the button when minimised</b> ({@link OwnWindow#front}).</li>
 * </ul>
 */
public class HandWin {
  /** The game's part. */
  public interface Host {
    /** The window the game is in (the owner), or null. */
    Window owner();
    /** The game's main panel: docking zones are measured on it and lit over it. */
    JComponent game();
    /** The hand's contents for a new window (the component that draws the cards, with anything the game puts round it). */
    JComponent content();
    /** The game's words ({@code ui.hand.title} "{0} hand", the HandDock keys, the layouts' names). */
    Strings words();
    /** The army whose hand the window shows now, in the game's words, or null before a game. */
    String army();
    /** That army's colour, for the band inside the window's edge. */
    Color colour();
    /** The layout the game takes when the window is docked (its own name for it: "BAND", "COLUMN", "ROWS"...). */
    void docked(String layout);
    /** The window opened or closed: the game lays its screen out again. */
    void placed();
    /** A layout's name in the game's words, for the lit zone. */
    default String layoutName(String layout) { return words() == null ? layout : words().t("ui.handLayout." + layout); }
    /** The docked layouts this game has, in its own names (with {@link #rowName()} for the bottom row), or null for all three
     *  (BAND, the row, COLUMN). A Shift-drag to an edge whose layout the game lacks lights nothing and docks nothing
     *  (core v0.225.1; Medieval, which had only the column, lit a band at the top and then docked to the column). */
    default java.util.Set<String> layouts() { return null; }
    /** The game's name for the bottom row layout ("ROW" or "ROWS"). */
    default String rowName() { return "ROW"; }
    /** The window's title when the game has its own, else null (then "&lt;army&gt; hand"). */
    default String title() { return null; }
    /** Whether the window shows the army band inside its edge (a classic look may not). */
    default boolean band() { return true; }
    /** Whether docking goes by Shift (core); false keeps a game's own (Napoleonics' 12 Days build keeps hold-to-dock). */
    default boolean shiftDock() { return true; }
    /** The cards' room in the window and what they need, as {cards component, needed size} after a paint, or null: the
     *  window then fits them as it opens, unless the player sized it. */
    default Object[] need() { return null; }
    /** The narrowest the fitted window may be (its toolbar, if any). */
    default int minWidth() { return 320; }
    /** Where a window never placed opens, on the screen. */
    default Point firstPlace() { JComponent g = game(); Point p = g != null && g.isShowing() ? g.getLocationOnScreen() : new Point(80, 80); return new Point(p.x + 120, p.y + 120); }
    /** Its size before the player sizes it. */
    default Dimension firstSize() { return new Dimension(720, 170); }
    /** Called with the window each time one is made (a game's extra listeners, key bindings). */
    default void made(Window w) { }
    /** The hand size the player is entitled to now (the Command cards the hand holds between turns; not the count of the
     *  moment, so the window does not jump at each play and draw), or 0: the older fit ({@link #need}). Given, the window
     *  is sized "just right" for it ({@link HandStrip#windowSize}) until the player sizes it (core v0.248.0). */
    default int handSize() { return 0; }
    /** Rows of other cards under the Command cards ({@link HandStrip#otherRows}: Napoleonics' Tactician cards), 0 for none. */
    default int otherRows() { return 0; }
    /** The card art's shape, {width, height}. */
    default Dimension cardShape() { return new Dimension(400, 560); }
    /** The player's own pieces on the screen, for where a window never placed first opens (the place that hides the
     *  fewest of them; {@link #bestPlace}). Empty: {@link #firstPlace}. */
    default java.util.List<Rectangle> ownPieces() { return java.util.Collections.emptyList(); }
    /** The battlefield's component, where a window never placed may open (the prompt, side bars and log stay clear); default
     *  the whole game panel. */
    default JComponent board() { return game(); }
  }

  /** <b>The hand in its own window is the default</b> (Mark, 2 Jan 2027, all UE modules: "a separate hand window should be
   *  the default (rather than "docked"). the board should use the available space freed up by that decision. but the hand
   *  window should only be activated and appear once the game starts and cards are dealt, or when some special rule
   *  requires it"). Pass it as {@code byDefault} to {@link #sync} and {@link #out}. A player who docked the hand keeps it
   *  docked (their choice is kept). */
  public static final boolean DEFAULT_OUT = true;

  /** The hand layout choice that puts the hand in its own window: first in every game's hand layout list, in the menu and
   *  in the settings (Mark, 2 Jan 2027: "can't find hand window as a card option"), ticked while {@link #out} holds. */
  public static final String WINDOW = "WINDOW";
  /** The words the game supplies (core keys, English here). */
  public static final java.util.Map<String, String> EN = new java.util.LinkedHashMap<>();
  static { EN.put("ui.handLayout.WINDOW", "In its own window"); }
  /** The game's hand layout choices with {@link #WINDOW} first. */
  public static String[] choices(String... docked) {
    String[] out = new String[docked.length + 1]; out[0] = WINDOW; System.arraycopy(docked, 0, out, 1, docked.length); return out;
  }
  /** Whether a hand layout choice is the one in force: {@link #WINDOW} while the hand is out, else the docked layout. */
  public boolean ticked(String choice, String dockedLayout, boolean byDefault) {
    boolean out = out(byDefault);
    return WINDOW.equals(choice) ? out : !out && choice.equals(dockedLayout);
  }
  /** A hand layout choice made: {@link #WINDOW} puts the hand out (its window opens now when {@code openNow}, as when the
   *  cards are in hand); a docked layout docks it there ({@link #dock}). */
  public void choose(String choice, boolean openNow) {
    if (WINDOW.equals(choice)) { prefs.putBoolean(key + ".detached", true); closedOut = false; if (openNow) open(); else host.placed(); }
    else dock(choice);
  }

  /** The marker that the window default has been applied on this computer (core v0.261.2). */
  static final String ADOPTED = ".outDefault";
  /**
   * <b>The window default reaches players who docked before it</b> (Mark, 2 Jan 2027, Napoleonics 0.1.548: "not setting up
   * with a detached hand window"): a "docked" choice saved before the window became the default ({@link #DEFAULT_OUT},
   * core v0.248.0) is set aside once, so the hand opens in its window; a dock after that is kept as the player's choice.
   * The window's place and size are kept. Called by the constructor; a game that reads {@code <key>.detached} itself calls
   * it first.
   * @return true when it set an old "docked" aside now
   */
  public static boolean adoptDefault(Preferences prefs, String key) {
    if (!DEFAULT_OUT || prefs.getBoolean(key + ADOPTED, false)) return false;
    boolean wasDocked = !prefs.getBoolean(key + ".detached", true);
    prefs.putBoolean(key + ".detached", true);
    prefs.putBoolean(key + ADOPTED, true);
    return wasDocked;
  }

  /** Auto's choice: the band above the battlefield on a wide map, the column beside the standard one. */
  public static String layout(String choice, boolean wideMap) { return "AUTO".equals(choice) ? (wideMap ? "BAND" : "COLUMN") : choice; }

  final Preferences prefs; final String key; final Host host;
  Window win; HandDock.Docker docker; long openedAt;
  /** Closed by the player, the hand still out of the strip (this game only: the next game opens it again). */
  boolean closedOut;
  /** Whether a prompt needed one of its cards at the last {@link #cardNeeded} (it reopens once when a need starts). */
  boolean needNow;
  /** The size this class last gave the window (opening, fitting): not saved as the player's. */
  Dimension setSize;
  /** Where a dragged window would dock, in the game panel's coordinates, and the layout; null when none. */
  Rectangle hint; String hintMode;

  /** prefs: the node (e.g. "ccnue/cardWindows"); key: this window's name in it ("hand"): key.x, .y, .w, .h, .sized, .detached. */
  public HandWin(Preferences prefs, String key, Host host) { this.prefs = prefs; this.key = key; this.host = host; adoptDefault(prefs, key); }

  public boolean isOpen() { return win != null && win.isDisplayable(); }
  /** The window, or null. */
  public Window window() { return isOpen() ? win : null; }
  /** Whether the player left the hand out in its window (kept on this computer). */
  public boolean detached(boolean byDefault) { return prefs.getBoolean(key + ".detached", byDefault); }
  /** Whether the hand is out of the strip: its window open, or closed by the player (the game then shows no docked hand;
   *  the hand icon with the card count opens it again). Games lay the screen out by this, not by {@link #isOpen}. */
  public boolean away() { return isOpen() || closedOut; }
  /** Whether the hand belongs in its window rather than a strip: open, closed by the player, or the player's choice (or
   *  the default) before the cards are dealt. Lay the board out by this from the start, so it takes the strip's room at
   *  once and does not change size when the window appears (Mark, 2 Jan 2027: "the board should use the available space
   *  freed up by that decision"). */
  public boolean out(boolean byDefault) { return away() || detached(byDefault); }
  /** Whether the player closed the window (the hand still out). */
  public boolean closedByPlayer() { return closedOut && !isOpen(); }
  /** Call on each refresh with whether a prompt now needs a card from this hand: a window the player closed opens again
   *  when such a need starts, so a closed hand never leaves him stuck. */
  public void cardNeeded(boolean need) {
    boolean starts = need && !needNow; needNow = need;
    if (starts && closedByPlayer()) SwingUtilities.invokeLater(() -> { if (closedByPlayer()) open(); });
  }

  /** The detach button pressed, the hand icon with the card count clicked, or the menu item: opens the window, or brings
   *  it back, closed or minimised. */
  public void open() {
    if (isOpen()) { front(); return; }
    closedOut = false;
    Window owner = host.owner();
    win = HandDock.window(owner, titleNow());
    ((RootPaneContainer) win).setContentPane(host.content());
    win.setMinimumSize(new Dimension(HandStrip.WIN_MIN_W, HandStrip.WIN_MIN_H));   // the cards always fit on it (HandStrip)
    boolean sized = prefs.getBoolean(key + ".sized", false);   // a size the player set wins (Mark, 2 Jan 2027: "the user's previously adjusted window position and size overrides this default")
    Dimension fit = sized ? null : handFit();
    int w = sized ? prefs.getInt(key + ".w", host.firstSize().width) : fit != null ? fit.width : host.firstSize().width;
    int h = sized ? prefs.getInt(key + ".h", host.firstSize().height) : fit != null ? fit.height : host.firstSize().height;
    Point at = prefs.getInt(key + ".x", Integer.MIN_VALUE) == Integer.MIN_VALUE ? null : new Point(prefs.getInt(key + ".x", 0), prefs.getInt(key + ".y", 0));
    if (at != null && !onScreen(new Rectangle(at.x, at.y, w, h))) at = null;   // kept for a screen no longer connected: placed afresh
    if (at == null) at = firstAt(new Dimension(w, h));
    win.setBounds(at.x, at.y, w, h);
    setSize = new Dimension(w, h); setAt = at; setWhen = System.currentTimeMillis(); fitFor = fitKey();
    Window me = win;
    win.addComponentListener(new ComponentAdapter() {
      void save() {
        if (win != me || OwnWindow.minimised(me)) return;
        Rectangle b = me.getBounds();
        if (b.x <= -30000 || b.y <= -30000) return;   // where Windows puts a minimised window
        boolean ours = System.currentTimeMillis() - setWhen < 400;   // the module's own placing, and the window manager settling it
        if (!ours && !b.getLocation().equals(setAt)) { prefs.putInt(key + ".x", b.x); prefs.putInt(key + ".y", b.y); }   // only where the player put it
        if (ours || b.getSize().equals(setSize)) return;   // the fit's size, not the player's
        prefs.putInt(key + ".w", b.width); prefs.putInt(key + ".h", b.height); prefs.putBoolean(key + ".sized", true);
      }
      @Override public void componentMoved(ComponentEvent e) { save(); }
      @Override public void componentResized(ComponentEvent e) { save(); }
    });
    win.addWindowListener(new WindowAdapter() {
      @Override public void windowClosing(WindowEvent e) { if (win == me) closedOut = true; }   // the hand stays out (not docked again)
      @Override public void windowClosed(WindowEvent e) { if (win == e.getWindow()) { win = null; gone(); } }   // closed by the player (close() cleans up itself)
    });
    prefs.putBoolean(key + ".detached", true);
    openedAt = System.currentTimeMillis();
    host.made(win);
    refresh();
    win.setVisible(true);
    if (!prefs.getBoolean(key + ".sized", false)) { if (fit != null) fitHandSoon(); else fitSoon(); }   // a size the player chose stays as they left it
    if (host.shiftDock()) follow();
    host.placed();
  }
  void gone() { clear(); host.placed(); }
  void clear() {
    win = null; if (docker != null) { docker.stop(); docker = null; }
    if (hint != null) { hint = null; hintMode = null; repaintGame(); }
  }
  /** Brings the open window to the front, also when minimised. */
  public void front() {
    if (!isOpen()) return;
    Window w = OwnWindow.front(win);
    if (w != win) { win = w; if (host.shiftDock()) follow(); }
  }
  /** Closes it without changing whether the player wants it out (the game closed, or the layout has no use for it). */
  public void close() { if (win != null) { Window w = win; clear(); w.dispose(); } }
  /** Closes the window as the player's close box does: the hand stays out, not docked again (Escape, {@link #escape}). */
  public void closeByPlayer() { if (isOpen()) { closedOut = true; close(); host.placed(); } }
  /** <b>Escape</b> (Mark, 1 Jan 2027, 11:17: "It should be toggling the player's hand window. In solo mode, it should close a
   *  non-active hand window - if open - and toggle the active hand window"; 11:18: "make that a core feature too"): closes
   *  every other hand's window that is open, and opens or closes {@code active}'s (opening it from the strip too). Never
   *  docks, and never touches the player aids. Bind it at the game's lowest Escape priority, so a dialogue, a tour, a picked
   *  card or line of sight keeps the key first. {@code active} may be null (no hand of this player's to show): the others
   *  still close. Returns true when it did anything. */
  public static boolean escape(HandWin active, HandWin... others) {
    boolean did = false;
    for (HandWin o : others) if (o != null && o != active && o.isOpen()) { o.closeByPlayer(); did = true; }
    if (active != null) { if (active.isOpen()) active.closeByPlayer(); else active.open(); did = true; }
    return did;
  }
  /** Docks the hand in a layout: closes the window and tells the game. */
  public void dock(String layout) {
    prefs.putBoolean(key + ".detached", false); closedOut = false;
    close();
    host.docked(layout);
    host.placed();
  }
  /** On each refresh of the game: open it if the player left it out (or byDefault), close it when not wanted. */
  public void sync(boolean wanted, boolean byDefault) {
    if (!wanted) { close(); closedOut = false; return; }   // (the next game opens it again)
    JComponent g = host.game();
    if (!isOpen() && !closedOut && g != null && g.isShowing() && detached(byDefault)) SwingUtilities.invokeLater(() -> { if (!isOpen() && !closedOut && g.isShowing()) open(); });
  }
  String titleNow() {
    String t = host.title();
    if (t != null) return t;
    String a = host.army();
    return HandWindow.title(host.words(), a == null ? "" : a).trim();
  }
  /** Title and band for the hand shown now (call on every repaint of the hand: one player may hold both hands). */
  public void refresh() {
    if (!isOpen()) return;
    if (host.handSize() > 0 && !prefs.getBoolean(key + ".sized", false) && !fitKey().equals(fitFor)) { fitFor = fitKey(); fitHandSoon(); }   // the hand size changed (not a play or a draw): fitted again
    String t = titleNow();
    if (win instanceof Dialog && !t.equals(((Dialog) win).getTitle())) ((Dialog) win).setTitle(t);
    if (win instanceof Frame && !t.equals(((Frame) win).getTitle())) ((Frame) win).setTitle(t);
    Container cp = ((RootPaneContainer) win).getContentPane();
    Color c = host.colour();
    if (host.band() && c != null && cp instanceof JComponent) {
      JComponent k = (JComponent) cp;
      if (!c.equals(k.getClientProperty("ccue.handWindow.colour"))) { k.setBorder(HandWindow.band(c)); k.putClientProperty("ccue.handWindow.colour", c); k.revalidate(); k.repaint(); if (host.handSize() > 0 && !prefs.getBoolean(key + ".sized", false)) fitHandSoon(); }   // the band takes room: fitted again
    }
  }
  /** Fits the window to its cards as it pops up, twice (fewer rows may suit the new shape); never narrower than minWidth. */
  void fitSoon() {
    javax.swing.Timer t = new javax.swing.Timer(120, null);
    int[] n = { 0 };
    t.addActionListener(e -> {
      if (win == null || !win.isShowing() || ++n[0] > 2) { t.stop(); return; }
      Object[] nd = host.need();
      if (nd == null || !(nd[0] instanceof JComponent) || !(nd[1] instanceof Dimension)) { t.stop(); return; }
      JComponent cards = (JComponent) nd[0]; Dimension need = (Dimension) nd[1];
      int dw = win.getWidth() - cards.getWidth(), dh = win.getHeight() - cards.getHeight();
      int w = Math.max(host.minWidth(), Math.min(win.getWidth(), need.width + dw)), h = Math.max(140, Math.min(win.getHeight(), need.height + dh));
      if (w != win.getWidth() || h != win.getHeight()) { setSize = new Dimension(w, h); win.setSize(w, h); } else t.stop();
    });
    t.start();
  }
  /** The size and place the module set last, when, and the hand size it was fitted for. */
  Point setAt; long setWhen; String fitFor = "";
  String fitKey() { return host.handSize() + "/" + host.otherRows(); }
  /** The usable screen the game is on (or the default screen). */
  public Rectangle screen() {
    JComponent g = host.game();
    GraphicsConfiguration gc = g != null && g.isShowing() ? g.getGraphicsConfiguration() : null;
    try {
      if (gc == null) gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
      Rectangle b = gc.getBounds(); Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
      return new Rectangle(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom);
    } catch (Throwable e) { return new Rectangle(0, 0, 1440, 875); }
  }
  /** Whether enough of r (its title bar's middle) is on a connected screen. */
  static boolean onScreen(Rectangle r) {
    try {
      Point p = new Point(r.x + Math.min(r.width / 2, 200), r.y + 10);
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) if (d.getDefaultConfiguration().getBounds().contains(p)) return true;
      return false;
    } catch (Throwable e) { return true; }
  }
  /** The window's size "just right" for the hand, as the window (frame and band round the cards' room), or null when the
   *  game gives no hand size. Before the window exists the frame is estimated; {@link #fitHandSoon} makes it exact. */
  Dimension handFit() {
    int hs = host.handSize(); if (hs <= 0) return null;
    Dimension shape = host.cardShape(), room = HandStrip.windowSize(hs, host.otherRows(), shape.width, shape.height, screen());
    return new Dimension(Math.max(host.minWidth(), room.width + frame.width), Math.max(HandStrip.WIN_MIN_H, room.height + frame.height));
  }
  /** The window's frame round the cards' room (title bar, border, band), measured once the window shows. */
  Dimension frame = new Dimension(16, 44);
  /** Sizes the open window "just right" for the hand (exact, once it shows), kept on the screen; twice, as a frame settles. */
  void fitHandSoon() {
    javax.swing.Timer t = new javax.swing.Timer(120, null);
    int[] n = { 0 };
    t.addActionListener(e -> {
      if (win == null || !win.isShowing() || ++n[0] > 8 || prefs.getBoolean(key + ".sized", false)) { t.stop(); return; }
      win.validate();   // the cards' room laid out at the window's present size before it is measured
      Object[] nd = host.need();
      Component cards = nd != null && nd[0] instanceof Component ? (Component) nd[0] : ((RootPaneContainer) win).getContentPane();
      if (cards.getWidth() > 0 && cards.getHeight() > 0) frame = new Dimension(win.getWidth() - cards.getWidth(), win.getHeight() - cards.getHeight());
      Dimension want = handFit(); if (want == null) { t.stop(); return; }
      if (want.width == win.getWidth() && want.height == win.getHeight()) { if (n[0] >= 3) t.stop(); return; }   // settled (a frame can still change as the window first shows)
      Rectangle sc = screen(), b = new Rectangle(win.getLocation(), want);
      if (b.x + b.width > sc.x + sc.width) b.x = Math.max(sc.x, sc.x + sc.width - b.width);   // grown past the screen's edge: moved back onto it
      if (b.y + b.height > sc.y + sc.height) b.y = Math.max(sc.y, sc.y + sc.height - b.height);
      setSize = want; setAt = b.getLocation(); setWhen = System.currentTimeMillis();
      win.setBounds(b);
    });
    t.start();
  }
  /** Where a window never placed (or kept for a screen no longer there) opens: the place over the game that hides the
   *  fewest of the player's own pieces ({@link Host#ownPieces}), else the game's {@link Host#firstPlace}. */
  Point firstAt(Dimension size) {
    java.util.List<Rectangle> mine = host.ownPieces();
    JComponent g = host.board() != null && host.board().isShowing() ? host.board() : host.game();
    if (mine == null || mine.isEmpty() || g == null || !g.isShowing()) return host.firstPlace();
    Point p = bestPlace(size, new Rectangle(g.getLocationOnScreen(), g.getSize()), mine);
    Rectangle sc = screen();
    return new Point(Math.max(sc.x, Math.min(p.x, sc.x + sc.width - size.width)), Math.max(sc.y, Math.min(p.y, sc.y + sc.height - size.height)));
  }
  /**
   * The place for a window of this size over {@code board} that covers the least of {@code pieces} (all on the screen):
   * tried along the board's top and bottom edges and its middle, left to right in eighths; the least covered area wins,
   * then the place nearer the top, then nearer the middle (Mark, 2 Jan 2027; coordinator: "first open where it hides as
   * little as possible of the player's own units, then remember where the player puts it").
   */
  public static Point bestPlace(Dimension size, Rectangle board, java.util.List<Rectangle> pieces) {
    int m = 8, x0 = board.x + m, x1 = Math.max(x0, board.x + board.width - size.width - m);
    int[] ys = { board.y + m, Math.max(board.y + m, board.y + board.height - size.height - m), board.y + Math.max(m, (board.height - size.height) / 2) };
    Point best = new Point(x0, ys[0]); long bestCost = Long.MAX_VALUE; int bestRank = Integer.MAX_VALUE;
    for (int yi = 0; yi < ys.length; yi++) for (int k = 0; k <= 8; k++) {
      int x = x0 + (x1 - x0) * k / 8;
      Rectangle w = new Rectangle(x, ys[yi], size.width, size.height);
      long cost = 0;
      for (Rectangle r : pieces) { Rectangle i = w.intersection(r); if (!i.isEmpty()) cost += (long) i.width * i.height; }
      int rank = yi * 100 + Math.abs(k - 4);
      if (cost < bestCost || (cost == bestCost && rank < bestRank)) { bestCost = cost; bestRank = rank; best = new Point(x, ys[yi]); }
    }
    return best;
  }
  void follow() {
    if (docker != null) docker.stop();
    docker = new HandDock.Docker(win, new HandDock.Host() {
      @Override public Rectangle gameOnScreen() { JComponent g = host.game(); return g != null && g.isShowing() ? new Rectangle(g.getLocationOnScreen(), g.getSize()) : null; }
      @Override public String modeAt(Rectangle w, Rectangle g) { return modeFor(HandDock.edge(w, g), host.rowName(), host.layouts()); }
      @Override public void hint(String mode, Rectangle zone) {
        JComponent g = host.game();
        hintMode = mode; hint = mode == null || g == null ? null : HandDock.zone(mode.equals(host.rowName()) ? "ROW" : mode, g.getSize());
        repaintGame();
      }
      @Override public void dock(String mode) { if (isOpen()) HandWin.this.dock(mode); }
    }).dragByContent();
  }
  /** The game's layout for an edge ({@link HandDock#edge}), or null when the game has no such docked layout. */
  public static String modeFor(String edge, String rowName, java.util.Set<String> layouts) {
    String m = "ROW".equals(edge) ? rowName : edge;
    return m == null || (layouts != null && !layouts.contains(m)) ? null : m;
  }
  void repaintGame() { JComponent g = host.game(); if (g != null) g.repaint(); }

  /** The lit zone where a dragged window would dock, over the game panel: call from its paintChildren. */
  public void paintHint(Graphics g0) {
    if (hint == null || hintMode == null) return;
    paintZone(g0, hint, HandDock.dockText(host.words(), host.layoutName(hintMode)), "COLUMN".equals(hintMode), host.game() != null ? host.game().getFont() : null);
  }
  /** A docking zone and its words, as every game draws it. */
  public static void paintZone(Graphics g0, Rectangle z, String words, boolean column, Font base) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new Color(90, 150, 230, 70)); g.fillRoundRect(z.x + 3, z.y + 3, z.width - 6, z.height - 6, 14, 14);
    g.setColor(new Color(90, 150, 230, 220)); g.setStroke(new BasicStroke(3f)); g.drawRoundRect(z.x + 3, z.y + 3, z.width - 6, z.height - 6, 14, 14);
    g.setFont((base != null ? base : new Font("SansSerif", Font.PLAIN, 12)).deriveFont(Font.BOLD, 14f)); FontMetrics fm = g.getFontMetrics();
    int tw = fm.stringWidth(words), tx = Math.max(z.x + 8, z.x + (z.width - tw) / 2), ty = column ? z.y + 60 : z.y + z.height / 2;
    g.setColor(new Color(20, 30, 60, 200)); g.fillRoundRect(tx - 10, ty - fm.getAscent(), tw + 20, fm.getHeight() + 6, 10, 10);
    g.setColor(Color.WHITE); g.drawString(words, tx, ty + 2);
    g.dispose();
  }
  /** The zone being lit now, or null (for tests and games that draw it themselves). */
  public Rectangle hint() { return hint; }
  public String hintMode() { return hintMode; }

  /** A click on the hand's strip: true when it hit the detach button at r (then the window opens or comes back). */
  public boolean click(Point p, Rectangle r) { if (r == null || !r.contains(p)) return false; open(); return true; }
  /** The detach button's tooltip at p, or null. */
  public String tip(Point p, Rectangle r) { return r != null && r.contains(p) ? HandDock.tip(host.words()) : null; }
}
