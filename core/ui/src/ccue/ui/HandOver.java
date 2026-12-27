package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Pass and play (Mark, 6 Dec 2026: "is pass and play supported - ie without accidentally revealing the other player's
 * hand?" ... "best have that then"): two people play both sides on one computer. When the decision passes to the other
 * side, every window of the module is covered with "Pass to the &lt;side&gt; player" and a button that only that player
 * presses once the other has looked away. Until it is pressed no hand is shown at all: not the new side's (its cards
 * stay hidden under the cover, and the game draws them only for {@link #mayShow}), and never the waiting side's, not even
 * face down or as a count beyond what the rules make public.
 *
 * <p>Solo play (one person, both sides) is unchanged: the cover is the game's own option, off by default, and the solo
 * "show both hands" option is ignored while it is on. Never in games against the computer, online, by email, for
 * observers, in replays or films ({@link Host#on} answers false there).
 *
 * <pre>
 *   HandOver ho = new HandOver(host);   // one per game panel
 *   ho.refresh();                       // from the game's refresh, after every step, undo and redo
 *   if (ho.active() &amp;&amp; !ho.mayShow("FRENCH")) ... draw no hand for that side
 *   ho.reset();                         // a new game or a game loaded
 * </pre>
 * The cover waits for the board to finish showing the last step ({@link Host#busy}; the board never runs ahead) and for
 * any modal dialog to close, so both players see what happened before the hand-over.
 */
public final class HandOver {
  /** What the cover needs from the game. Called on the display thread. */
  public interface Host {
    /** Is pass and play on here now: the game's option ticked, both sides played on this screen by people, not an
     *  observer, a replay or a film? */
    boolean on();
    /** The side that must decide now, in the game's own key ("FRENCH", "TOP"...), or null between steps (nothing changes). */
    String deciding();
    /** The side's name as players read it (the scenario's own: "French", "Allies", "Carthaginian"). */
    String sideName(String side);
    /** The army colour for the cover's tint; null for the default dark green. */
    default Color sideColour(String side) { return null; }
    /** Is the board still showing the last step (dice, moves, hits)? The cover waits for it. Answer it from the game's one
     *  "shown" signal (core v0.96.0: {@code ccue.show.Shown.busy()}), never from a board flag of its own (finding 15). */
    default boolean busy() { return false; }
    /** The windows to cover; by default every showing window of the program. */
    default List<Window> windows() { return showingWindows(); }
    /** The player pressed the button: the side's cards may be shown now (repaint the hands). */
    void revealed(String side);
    /** The game's words for a key, or null (English then, {@link #EN}). */
    default String text(String key, Object... args) { return null; }
  }

  /** English for every key. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.handOver.title", "Pass to the {0} player" },
      { "ui.handOver.line", "The {0} player takes the computer and presses the button once the other player has looked away. Until then no cards are shown." },
      { "ui.handOver.show", "Show the {0} cards" },
      { "ui.handOver.showTip", "Only the {0} player presses this (Enter or Space)." },
      { "ui.handOver.hidden", "Cards hidden until the {0} player takes the computer." },
      { "ui.handOver.option", "Pass and play: hide each side''s cards until its player takes the computer" },
      { "ui.handOver.optionTip", "For two people playing both sides on one computer. When play passes to the other side the screen is covered until that side''s player presses to see their cards. The other side''s hand is never shown, not even face down. Not used when one person plays both sides (solo)." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  // ---------------------------------------------------------------- the rule, without Swing (tested headless)

  /** Which side's cards may be seen now. Pure logic: {@code HandOverTest}. */
  public static final class Gate {
    private String shown;
    /** The side whose player last pressed (whose cards may be seen), or null. */
    public String shown() { return shown; }
    /** Must the screen be covered before {@code deciding} may see anything? (Also at the start: nobody has pressed yet.) */
    public boolean wants(boolean on, String deciding) { return on && deciding != null && !deciding.equals(shown); }
    /** The side's player pressed the button. */
    public void reveal(String side) { shown = side; }
    /** May this side's cards be drawn face up now? Always true when pass and play is off. */
    public boolean mayShow(boolean on, String side) { return !on || (side != null && side.equals(shown)); }
    /** A new game: nobody has pressed. */
    public void reset() { shown = null; }
  }

  // ---------------------------------------------------------------- the cover

  private final Host host;
  private final Gate gate = new Gate();
  private final Map<JRootPane, Cover> covers = new LinkedHashMap<>();
  private String coverFor;   // the side the cover is up for (null: no cover)
  private final javax.swing.Timer retry;   // waits for the board, a modal dialog, and new windows while covered
  private KeyEventDispatcher keys;

  public HandOver(Host host) {
    this.host = host;
    retry = new javax.swing.Timer(150, e -> refresh());
    retry.setRepeats(true);
  }

  /** Is pass and play on now? */
  public boolean active() { try { return host.on(); } catch (RuntimeException e) { return false; } }
  /** May this side's cards be drawn face up now? (True for every side when pass and play is off.) None while a hand-over
   *  is due, even before the cover is up (the board finishing the last step): the side that played is no longer at the
   *  screen alone. */
  public boolean mayShow(String side) {
    boolean on = active();
    if (!on) return true;
    String d = null; try { d = host.deciding(); } catch (RuntimeException ignored) { }
    return !gate.wants(on, d) && gate.mayShow(on, side);
  }
  /** Is the cover up? */
  public boolean covered() { return coverFor != null; }
  /** The side whose player last pressed, or null. */
  public String shown() { return gate.shown(); }
  /** A new game or a game loaded: nobody has pressed; the next refresh covers the screen for the side to decide. */
  public void reset() { gate.reset(); uncover(); }
  /** Take the cover down for good (the game closed). */
  public void dispose() { gate.reset(); uncover(); retry.stop(); }

  /** Check after every change of the game (step, undo, redo, option, window opened). */
  public void refresh() {
    boolean on = active();
    String d = null; try { d = host.deciding(); } catch (RuntimeException ignored) { }
    if (!gate.wants(on, d)) {
      if (covered()) uncover();
      if (!on) gate.reset();
      retry.stop();
      return;
    }
    if (covered() && d.equals(coverFor)) { coverNew(); return; }   // already up: cover windows opened since
    boolean wait = false; try { wait = host.busy(); } catch (RuntimeException ignored) { }
    if (wait || modalUp()) { if (!covered()) { retry.start(); return; } }
    cover(d);
  }

  private void cover(String side) {
    if (covered() && !side.equals(coverFor)) uncover();
    coverFor = side;
    coverNew();
    if (keys == null) {
      keys = ev -> {
        if (!covered()) return false;
        Object src = ev.getSource();
        if (src instanceof Component && SwingUtilities.getAncestorOfClass(Cover.class, (Component) src) != null) return false;
        if (src instanceof Cover) return false;
        int mod = ev.getModifiersEx() & (InputEvent.META_DOWN_MASK | InputEvent.CTRL_DOWN_MASK);
        if (mod != 0 && ev.getKeyCode() == KeyEvent.VK_Q) return false;   // quitting still works
        if (ev.getID() == KeyEvent.KEY_PRESSED && (ev.getKeyCode() == KeyEvent.VK_ENTER || ev.getKeyCode() == KeyEvent.VK_SPACE)) {
          Cover c = first(); if (c != null) SwingUtilities.invokeLater(c.show::doClick);
        }
        return true;   // nothing reaches the game under the cover
      };
      KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keys);
    }
    retry.start();   // keeps covering windows that open while it is up
  }

  private Cover first() { for (Cover c : covers.values()) if (c.isShowing()) return c; return null; }

  private void coverNew() {
    String side = coverFor; if (side == null) return;
    List<Window> ws; try { ws = host.windows(); } catch (RuntimeException e) { ws = showingWindows(); }
    boolean focused = false;
    for (Window w : ws) {
      if (!(w instanceof RootPaneContainer) || !w.isShowing()) continue;
      JRootPane rp = ((RootPaneContainer) w).getRootPane(); if (rp == null) continue;
      Cover c = covers.get(rp);
      if (c == null || c.getParent() == null) {
        c = new Cover(side);
        JLayeredPane lp = rp.getLayeredPane();
        lp.add(c, JLayeredPane.MODAL_LAYER);
        c.setBounds(0, 0, lp.getWidth(), lp.getHeight());
        Cover cc = c;
        ComponentListener fit = new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { cc.setBounds(0, 0, lp.getWidth(), lp.getHeight()); } };
        lp.addComponentListener(fit); c.fit = fit;
        covers.put(rp, c);
        lp.revalidate(); lp.repaint();
        if (!focused && w.isFocused()) { c.show.requestFocusInWindow(); focused = true; }
      }
    }
    Magnifier.hide();
  }

  private void uncover() {
    coverFor = null;
    for (Map.Entry<JRootPane, Cover> e : covers.entrySet()) {
      Cover c = e.getValue(); Container p = c.getParent();
      if (p != null) { p.removeComponentListener(c.fit); p.remove(c); p.repaint(); }
    }
    covers.clear();
    if (keys != null) { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keys); keys = null; }
  }

  private void press() {
    String side = coverFor; if (side == null) return;
    gate.reveal(side);
    uncover();
    retry.stop();
    try { host.revealed(side); } catch (RuntimeException ignored) { }
  }

  /** Every showing window of the program that can be covered (frames, dialogs, the hand and map windows). */
  public static List<Window> showingWindows() {
    List<Window> l = new ArrayList<>();
    for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof RootPaneContainer) l.add(w);
    return l;
  }

  private static boolean modalUp() {
    for (Window w : Window.getWindows()) if (w instanceof Dialog && w.isShowing() && ((Dialog) w).isModal()) return true;
    return false;
  }

  String t(String key, Object... args) {
    String v = null;
    try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null) return v;
    String p = EN.get(key);
    return p == null ? key : MessageFormat.format(p, args);
  }

  /** The option's label and hover, for the game's options menu. */
  public static String optionLabel(Host h) { return new HandOver(h).t("ui.handOver.option"); }

  // ---------------------------------------------------------------- the cover's look

  static final Color DEFAULT_TINT = new Color(0x24301f);

  /** One window's cover: opaque, army-tinted, the words and the button in the middle; swallows every click. */
  final class Cover extends JComponent {
    final JButton show;
    ComponentListener fit;
    private final Color tint;

    Cover(String side) {
      String name = host.sideName(side);
      Color c = null; try { c = host.sideColour(side); } catch (RuntimeException ignored) { }
      tint = c == null ? DEFAULT_TINT : darker(c);
      setOpaque(true);
      setLayout(new GridBagLayout());
      setFocusable(true);
      MouseAdapter swallow = new MouseAdapter() { };
      addMouseListener(swallow); addMouseMotionListener(swallow); addMouseWheelListener(swallow);
      setCursor(Cursor.getDefaultCursor());

      JPanel box = new JPanel(); box.setOpaque(false);
      box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
      JLabel title = new JLabel(t("ui.handOver.title", name), SwingConstants.CENTER);
      title.setForeground(Color.WHITE); title.setFont(title.getFont().deriveFont(Font.BOLD, 30f));
      title.setAlignmentX(0.5f);
      JLabel line = new JLabel("<html><div style='text-align:center;width:420px'>" + esc(t("ui.handOver.line", name)) + "</div></html>", SwingConstants.CENTER);
      line.setForeground(new Color(235, 230, 215)); line.setFont(line.getFont().deriveFont(Font.PLAIN, 15f));
      line.setAlignmentX(0.5f);
      show = PromptKit.button(t("ui.handOver.show", name), PromptKit.Role.GO, null, HandOver.this::press);
      show.setToolTipText(t("ui.handOver.showTip", name));
      show.setAlignmentX(0.5f);
      box.add(title); box.add(Box.createVerticalStrut(14)); box.add(line); box.add(Box.createVerticalStrut(22)); box.add(show);
      add(box);
    }

    @Override protected void paintComponent(Graphics g) {
      g.setColor(tint); g.fillRect(0, 0, getWidth(), getHeight());
    }
  }

  static Color darker(Color c) {
    // dark enough for white words at 6:1 or better, still the army's colour
    float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
    Color d = Color.getHSBColor(hsb[0], Math.min(hsb[1], 0.75f), Math.min(hsb[2], 0.38f));
    return d;
  }

  private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
