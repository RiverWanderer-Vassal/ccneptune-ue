package ccue.ui;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Path2D;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import javax.swing.*;

/**
 * Undo and Redo (docs/standards.md, "Undo and Redo" and "Keyboard"; from CCN UE, Mark 13–15 Nov 2026, #332; one piece for
 * every game, Mark 19 Nov 2026): the two buttons, a pair of the same size, each a drawn turning arrow, the one the
 * other's mirror image ("not symmetrical ... show good recognisable icons - let tooltips explain what is possible and
 * what's going on"); their hover says what each would do now or why it can't; and the keys: Ctrl+Z (Cmd+Z) and Page Up
 * undo, Ctrl+Y or Ctrl+Shift+Z (Cmd+Shift+Z) and Page Down (when there is something to redo) redo, Ctrl/Cmd+J (or Shift+F8) a comment on the
 * last action. The rules (how far back) are core's {@link ccue.engine.Undo}; the game does the undo and the redo.
 *
 * Strings the game supplies: {@code ui.undo.name, .keys, .takesBack, .rule, .nothing, .cannot}, {@code ui.redo.name,
 * .keys, .keysMac, .one, .many, .none, .rule}.
 */
public final class UndoRedo {
  /** What the game does. */
  public interface Host {
    boolean canUndo();
    /** Why Undo can't be used now (translated), or null / empty for no reason to show. */
    String undoWhyNot();
    void requestUndo();
    boolean canRedo();
    /** How many undone steps Redo can put back. */
    int redoSteps();
    void requestRedo();
  }

  public final JButton undo = new ReadableButton(new Arrow(false)), redo = new ReadableButton(new Arrow(true));
  final Host host; final Strings s;

  public UndoRedo(Host host, Strings s) {
    this.host = host; this.s = s;
    undo.addActionListener(e -> host.requestUndo());
    redo.addActionListener(e -> host.requestRedo());
    for (JButton b : new JButton[] { undo, redo }) { b.setMargin(new Insets(2, 4, 2, 4)); b.setFocusable(false); }
    undo.getAccessibleContext().setAccessibleName(s.t("ui.undo.name")); redo.getAccessibleContext().setAccessibleName(s.t("ui.redo.name"));
    redo.setEnabled(false);
  }

  /** The pair side by side, the same size. */
  public JPanel pair() {
    JPanel p = new JPanel(new GridLayout(1, 2, 3, 0)); p.setOpaque(false);
    p.add(undo); p.add(redo); return p;
  }

  /** After each step: enabled or not, and the hover (lastStep: the last step's first log line in the player's language). */
  public void refresh(int historySize, String lastStep) {
    boolean can = host.canUndo();
    undo.setEnabled(can); redo.setEnabled(host.canRedo());
    boolean mac = mac();
    String keys = s.t("ui.undo.keys", mac ? "Cmd" : "Ctrl");
    String u;
    if (can) u = tip(s.t("ui.undo.name") + "  (" + keys + ")", s.t("ui.undo.takesBack", lastStep == null ? "–" : lastStep), s.t("ui.undo.rule"));
    else {
      String why = host.undoWhyNot();
      if (why == null || why.isEmpty()) why = s.t(historySize <= 1 ? "ui.undo.nothing" : "ui.undo.cannot");
      u = tip(s.t("ui.undo.name") + "  (" + keys + ")", why, s.t("ui.undo.rule"));
    }
    undo.setToolTipText(u);
    int n = host.redoSteps();
    String rk = "  (" + s.t(mac ? "ui.redo.keysMac" : "ui.redo.keys") + ")";
    redo.setToolTipText(n > 0 ? tip(s.t("ui.redo.name") + rk, s.t(n == 1 ? "ui.redo.one" : "ui.redo.many", n), s.t("ui.redo.rule"))
                              : tip(s.t("ui.redo.name") + rk, s.t("ui.redo.none"), s.t("ui.redo.rule")));
  }

  static boolean mac() { return !GraphicsEnvironment.isHeadless() && Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() == InputEvent.META_DOWN_MASK; }
  public static String tip(String head, String line, String note) {
    return "<html><div style='width:300px'><b>" + esc(head) + "</b><br>" + esc(line) + "<br><span style='color:#666'>" + esc(note) + "</span></div></html>";
  }
  static String esc(String x) { return x == null ? "" : x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /**
   * The keys, from any of the module's windows (not from a modal dialog, and not while typing: an empty text line passes
   * Ctrl/Cmd+Z and its Redo). Install with {@code KeyboardFocusManager.addKeyEventDispatcher} in the panel's addNotify
   * and remove it in removeNotify.
   * @param panel   the game panel (its window is the main one)
   * @param off     true while the keys belong to something else (a tour using Page Up, no game)
   * @param ownWin  whether a window is one of the module's own (the battlefield's, the hand's) besides the panel's
   * @param comment the comment window (Ctrl/Cmd+J, also Shift+F8), or null
   */
  public KeyEventDispatcher keys(Component panel, BooleanSupplier off, Predicate<Window> ownWin, Runnable comment) { return keys(panel, off, ownWin, comment, null); }
  /**
   * As {@link #keys(Component, BooleanSupplier, Predicate, Runnable)}, with F8 holding the clocks (core standard "F8
   * holds the clocks; Ctrl/Cmd+J comments", from CCN 0.1.483, Mark 22 Dec 2026: "F8 for hold the clock, like in v4 /
   * v5"; F8 needs Fn on many keyboards, so the comment moved to Ctrl/Cmd+J, Shift+F8 still working).
   * @param holdClocks F8: hold the clocks, or resume them (the game's PlayerClocks pause/resume, told to the table; a game
   *                   without clocks says so), or null
   */
  public KeyEventDispatcher keys(Component panel, BooleanSupplier off, Predicate<Window> ownWin, Runnable comment, Runnable holdClocks) {
    return e -> {
      if (e.getID() != KeyEvent.KEY_PRESSED || !panel.isShowing() || off.getAsBoolean()) return false;
      Window w = SwingUtilities.getWindowAncestor(panel);
      KeyboardFocusManager kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager();
      Window active = kfm.getActiveWindow();
      boolean own = w != null && (w.isFocused() || active != null && ownWin.test(active));
      int mods0 = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
      if (own && e.getKeyCode() == KeyEvent.VK_F8 && mods0 == 0 && holdClocks != null) { SwingUtilities.invokeLater(holdClocks); return true; }
      if (own && comment != null && (e.getKeyCode() == KeyEvent.VK_F8 && mods0 == InputEvent.SHIFT_DOWN_MASK
          || e.getKeyCode() == KeyEvent.VK_J && mods0 == Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx())) { SwingUtilities.invokeLater(comment); return true; }
      if (w == null || active == null || active != w && active instanceof Dialog && ((Dialog) active).isModal()) return false;
      Component fo = kfm.getFocusOwner();
      boolean typing = fo instanceof javax.swing.text.JTextComponent && ((javax.swing.text.JTextComponent) fo).isEditable();
      if (typing && !((javax.swing.text.JTextComponent) fo).getText().isEmpty()) return false;
      int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx(), mods = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
      int k = e.getKeyCode();
      boolean z = k == KeyEvent.VK_Z && mods == menu, pgUp = k == KeyEvent.VK_PAGE_UP && mods == 0 && !typing;
      boolean y = (k == KeyEvent.VK_Z && mods == (menu | InputEvent.SHIFT_DOWN_MASK)) || (k == KeyEvent.VK_Y && mods == menu && menu != InputEvent.META_DOWN_MASK);
      boolean pgDn = k == KeyEvent.VK_PAGE_DOWN && mods == 0 && !typing && host.canRedo();   // otherwise Page Down stays VASSAL's (the next step through a log)
      if (y || pgDn) { if (host.canRedo()) host.requestRedo(); return true; }
      if (!z && !pgUp) return false;
      host.requestUndo();
      return true;
    };
  }

  /** Undo's and Redo's icon: a turning arrow, drawn so the two are mirror images (no font has both the same). */
  public static final class Arrow implements Icon, ReadableButton.SelfDimming {
    final boolean redo;
    public Arrow(boolean redo) { this.redo = redo; }
    @Override public int getIconWidth() { return 20; }
    @Override public int getIconHeight() { return 16; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.translate(x, y);
      if (redo) { g.translate(20, 0); g.scale(-1, 1); }
      g.setColor(c.isEnabled() ? c.getForeground() : ReadableButton.TEXT);   // greyed but readable (ReadableButton)
      g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      Path2D p = new Path2D.Double(); p.moveTo(16, 13); p.curveTo(17.5, 7, 13, 3.5, 9, 3.5); p.lineTo(5, 3.5); g.draw(p);
      Path2D h = new Path2D.Double(); h.moveTo(8, 0.5); h.lineTo(4, 3.5); h.lineTo(8, 6.5); g.draw(h);
      g.dispose();
    }
  }
}
