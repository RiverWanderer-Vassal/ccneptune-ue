// SPDX-License-Identifier: LGPL-2.1-only
package ccue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.util.*;
import javax.swing.*;

/**
 * The toolbar's Online button (from CCN UE, Mark 17 Nov 2026; core v0.225.0). Vassal's server button (the two arrows)
 * toggles a server panel that has no place beside the Ultimate Edition's battlefield: nothing showed, and on a Mac it
 * could hang the module. Hooked here, the same button opens a small menu: connect or disconnect, Join a game…, leave this
 * game's room for the Main Room, and the rooms and players in a window of their own; then the game's own items (turn-based
 * games, Discord notes...). The button stays Vassal's; only what it does changes. Reaches Vassal through
 * {@link VassalHooks} only.
 */
public final class OnlineButton {
  private OnlineButton() {}

  /** What the game supplies. */
  public interface Host {
    String t(String key, Object... args);
    /** The label of Join a game… in this game's words. */
    String joinLabel();
    void joinGame();
    /** The game's own items, after a separator (none by default). */
    default void more(JPopupMenu m, Window owner) {}
  }

  private static boolean hooked;

  /** Hooks Vassal's server button once it exists; true when done (call again later when false). */
  public static boolean hook(Host h) {
    if (hooked) return true;
    try {
      GameModule gm = GameModule.getGameModule();
      VASSAL.chat.ui.ChatServerControls sc = gm == null ? null : gm.getServerControls(); if (sc == null) return false;
      JButton b = VassalHooks.chatLaunch(sc); if (b == null) return false;
      for (java.awt.event.ActionListener l : b.getActionListeners()) b.removeActionListener(l);
      b.addActionListener(e -> menu(b, h));
      b.setToolTipText(h.t("ui.online.buttonTip"));
      pinToolbar();
      hooked = true; return true;
    } catch (RuntimeException e) { return false; }   // Vassal's button as it was
  }
  /** Whether the button is hooked (for tests). */
  public static boolean hooked() { return hooked; }

  /** Vassal's server toolbar stays put (it could float off in a window of its own). */
  public static void pinToolbar() {
    try {
      VASSAL.chat.ui.ChatServerControls sc = GameModule.getGameModule().getServerControls();
      JToolBar tb = sc == null ? null : sc.getToolbar(); if (tb == null) return;
      if (tb.getUI() instanceof javax.swing.plaf.basic.BasicToolBarUI && ((javax.swing.plaf.basic.BasicToolBarUI) tb.getUI()).isFloating())
        ((javax.swing.plaf.basic.BasicToolBarUI) tb.getUI()).setFloating(false, null);
      tb.setFloatable(false);
    } catch (RuntimeException e) { /* as Vassal has it */ }
  }

  /** The menu, under the button. */
  public static JPopupMenu menu(Component near, Host h) {
    GameModule gm = GameModule.getGameModule();
    VASSAL.build.module.ServerConnection sv = gm.getServer();
    boolean on = sv != null && sv.isConnected();
    JPopupMenu m = new JPopupMenu();
    JMenuItem conn = new JMenuItem(h.t(on ? "ui.online.disconnect" : "ui.online.connect"));
    conn.setEnabled(sv != null);
    conn.addActionListener(e -> { if (sv != null) sv.setConnected(!on); });
    m.add(conn);
    JMenuItem join = new JMenuItem(h.joinLabel()); join.addActionListener(e -> h.joinGame()); m.add(join);
    VASSAL.chat.ChatServerConnection cs = sv instanceof VASSAL.chat.ChatServerConnection ? (VASSAL.chat.ChatServerConnection) sv : null;
    VASSAL.chat.Room main = null, here = null;
    if (cs != null && on) {
      try { here = cs.getRoom(); for (VASSAL.chat.Room r : cs.getAvailableRooms()) if (VASSAL.chat.ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName())) main = r; } catch (RuntimeException e) { }
    }
    final VASSAL.chat.Room toMain = main;
    JMenuItem leave = new JMenuItem(h.t("ui.online.leaveRoom", here == null ? "" : here.getName()));
    leave.setEnabled(toMain != null && here != null && !here.getName().equals(toMain.getName()));
    leave.addActionListener(e -> { try { cs.setRoom(toMain); } catch (RuntimeException ex) { } });
    m.add(leave);
    m.addSeparator();
    Window owner = gm.getPlayerWindow();
    JMenuItem rooms = new JMenuItem(h.t("ui.online.rooms")); rooms.addActionListener(e -> Rooms.open(owner, h.t("ui.online.rooms"))); m.add(rooms);
    int before = m.getComponentCount();
    m.addSeparator(); h.more(m, owner);
    if (m.getComponentCount() == before + 1) m.remove(before);   // no items of the game's own: no separator
    if (near != null && near.isShowing()) m.show(near, 0, near.getHeight());
    return m;
  }

  /** Vassal's rooms-and-players panel in a window of its own; put back on closing. */
  public static final class Rooms {
    private Rooms() {}
    static JDialog win; static Container home; static Object homeAt;
    public static void open(Window owner, String title) {
      if (win != null && win.isDisplayable()) { win.toFront(); return; }
      VASSAL.chat.ui.ChatServerControls sc = GameModule.getGameModule().getServerControls(); if (sc == null) return;
      JPanel cp = sc.getControls(); if (cp == null) return;
      pinToolbar();
      home = cp.getParent(); homeAt = null;
      if (home instanceof JSplitPane) homeAt = ((JSplitPane) home).getLeftComponent() == cp ? JSplitPane.LEFT : JSplitPane.RIGHT;
      if (home != null) { home.remove(cp); home.revalidate(); home.repaint(); }
      cp.setVisible(true);
      win = new JDialog(owner, title); win.setModalityType(Dialog.ModalityType.MODELESS);
      win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      win.getContentPane().add(cp, BorderLayout.CENTER);
      win.setSize(560, 520); win.setLocationRelativeTo(owner);
      win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { putBack(cp); } });
      win.setVisible(true);
    }
    static void putBack(JPanel cp) {
      JDialog w = win; win = null;
      if (w != null) w.getContentPane().remove(cp);
      if (home instanceof JSplitPane) { if (JSplitPane.LEFT.equals(homeAt)) ((JSplitPane) home).setLeftComponent(cp); else ((JSplitPane) home).setRightComponent(cp); }
      else if (home != null) home.add(cp);
      if (home != null) { home.revalidate(); home.repaint(); }
    }
  }

  /** The words in English (keys {@code ui.online.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.online.buttonTip", "Online: connect or disconnect, join a game, leave this game's room, rooms and players");
    m.put("ui.online.connect", "Connect to the Vassal server");
    m.put("ui.online.disconnect", "Disconnect from the Vassal server");
    m.put("ui.online.leaveRoom", "Leave the room {0} (back to the Main Room)");
    m.put("ui.online.rooms", "Rooms and players…");
    EN = Collections.unmodifiableMap(m);
  }
}
