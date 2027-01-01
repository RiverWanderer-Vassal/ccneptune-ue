package ccue.ui;

import java.awt.*;
import java.awt.event.KeyEvent;
import javax.swing.*;

/**
 * The battlefield's own window (#385, Mark, 14 Nov 2026; core standards "The battlefield in a window of its own"). One
 * window, kept while it is wanted: in a game it holds the battlefield with its side bars, prompt and hand rows (the
 * game panel's part); in the scenario chooser, before Start, the battle being chosen (set-up), so it can sit full size
 * on another screen while the chooser stays on the main one, and the game carries on in the same window. It opens
 * filling the screen it was last on. Where it was is kept on this computer only (java.util.prefs, as the hand's window),
 * never in VASSAL's settings. Detached or not lasts for the session only: the module always starts with the battlefield
 * in the main window (Mark, 16 Nov 2026: "don't start with the map as a separate window"); the ⧉ button detaches it
 * again, onto the screen it was last on. F6 in either window brings the other to the front.
 *
 * In core from v0.15.0 (from CCN UE; Mark, 19 Nov 2026: a core design feature). Game-neutral: the game decides what goes
 * in (its battlefield part) and sets {@link #prefsNode} once (CCN keeps "ccnue/battleWindow").
 */
public final class BattlefieldWindow {
  private BattlefieldWindow() {}
  /** Where the window's place is kept (java.util.prefs, this computer only): one node per game. */
  public static String prefsNode = "ccue/battleWindow";
  private static JFrame win;
  private static Component content;
  /** Told when the player closes the window (the content goes back where it came from). */
  private static Runnable onClose;
  public static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node(prefsNode); }
  /** Whether the player wants the battlefield in its own window, this session (detached and not closed). */
  private static boolean wanted;
  public static boolean wanted() { return wanted; }
  public static boolean isOpen() { return win != null && win.isDisplayable(); }
  public static JFrame frame() { return win; }
  public static boolean holds(Component c) { return isOpen() && content == c; }
  public static boolean isActive() { return isOpen() && win.isActive(); }
  public static void toFront() { if (isOpen()) { OwnWindow.front(win); win.requestFocus(); } }   // a minimised one comes back too

  /** Shows c in the window (opening it if need be, over main's screen or the one it was last on). */
  public static void show(Window main, Component c, String title, Runnable closed) {
    onClose = closed;
    if (!isOpen()) create(main);
    if (content != c) { content = c; win.setContentPane(c instanceof Container ? (Container) c : wrap(c)); }
    if (title != null && !title.equals(win.getTitle())) win.setTitle(title);
    win.getContentPane().revalidate(); win.repaint();
    if (!win.isVisible()) win.setVisible(true);
    ChatPlace.gameAway(true);   // a docked chat takes the main window's room (core v0.46.0)
  }
  private static Container wrap(Component c) { JPanel p = new JPanel(new BorderLayout()); p.add(c); return p; }
  /** The content taken out (it is going back to the main window); the window stays only if something else comes in. */
  public static void release(Component c) { if (content == c) { content = null; if (win != null) win.setContentPane(new JPanel()); ChatPlace.gameAway(false); } }
  /** Closes the window. byPlayer: remembered as no longer wanted. */
  public static void close(boolean byPlayer) {
    if (byPlayer) wanted = false;
    if (win != null) { JFrame w = win; win = null; Runnable r = onClose; onClose = null; content = null; w.dispose(); ChatPlace.gameAway(false); if (r != null) r.run(); }
  }
  /** Opened or closed by the player's choice (the board's ⧉ button, More…). */
  public static void setWanted(boolean on) { wanted = on; prefs().remove("detached"); }   // the old remembered setting goes

  private static void create(Window main) {
    win = new JFrame();
    if (main != null) win.setIconImages(main.getIconImages());
    java.util.prefs.Preferences p = prefs();
    Rectangle saved = p.getInt("w", 0) > 0 ? new Rectangle(p.getInt("x", 0), p.getInt("y", 0), p.getInt("w", 0), p.getInt("h", 0)) : null;
    GraphicsConfiguration gc = main != null ? main.getGraphicsConfiguration() : null;
    for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())
      if (saved != null && d.getDefaultConfiguration().getBounds().intersects(saved)) gc = d.getDefaultConfiguration();
    Rectangle sb = new Rectangle(0, 0, 1440, 875);
    if (gc != null) { Rectangle b = gc.getBounds(); Insets i = Toolkit.getDefaultToolkit().getScreenInsets(gc); sb = new Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom); }
    boolean full = p.getBoolean("full", true);
    win.setBounds(full || saved == null ? sb : saved);
    if (full) win.setExtendedState(Frame.MAXIMIZED_BOTH);
    win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    win.addComponentListener(new java.awt.event.ComponentAdapter() {
      void save() { if (win == null || !win.isShowing()) return; Rectangle b = win.getBounds(); java.util.prefs.Preferences q = prefs(); q.putInt("x", b.x); q.putInt("y", b.y); q.putInt("w", b.width); q.putInt("h", b.height); q.putBoolean("full", (win.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0); }
      @Override public void componentMoved(java.awt.event.ComponentEvent e) { save(); }
      @Override public void componentResized(java.awt.event.ComponentEvent e) { save(); }
    });
    win.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosing(java.awt.event.WindowEvent e) { close(true); }
    });
    swapKey(win.getRootPane(), main);
  }
  /** F6 in this root pane: the other window (the battlefield's or the main one) to the front. */
  public static void swapKey(JRootPane rp, Window main) {
    if (rp == null || rp.getClientProperty("ccue.f6") != null) return;
    rp.putClientProperty("ccue.f6", Boolean.TRUE);
    rp.registerKeyboardAction(e -> swap(main), KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
  }
  public static void swap(Window main) {
    if (!isOpen()) return;
    Window to = win.isActive() ? main : win;
    if (to != null) { to.toFront(); to.requestFocus(); }
  }
  public static Window main(Component c) { return SwingUtilities.getWindowAncestor(c) == win && win != null ? null : SwingUtilities.getWindowAncestor(c); }
}
