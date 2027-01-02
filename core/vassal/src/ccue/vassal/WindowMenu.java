package ccue.vassal;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import ccue.ui.ChatPlace;

/** A "Window" menu on the main window's menu bar that lists every window the module (or Vassal) has open, so one
 *  hidden behind the board can be brought to the front (Mark, Epic Medellín game, 17 Dec 2026). Rebuilt each time it
 *  opens. Core since v0.140.0 (from CCN UE); the caller passes the words (keys ui.window.menu, ui.window.none in CCN).
 *  From v0.158.0 it always starts with Chat (Mark, 29 Dec 2026: "how am i supposed to bring up the chat window these
 *  days ... should it be a standard option in the Window menu ?"): the chat shown, ready to type in, wherever it sits
 *  ({@link ChatPlace#show}); greyed off the battlefield, where there is no chat; left out where the game has no
 *  ChatPlace. The way back for a minimised chat, with its count of new lines (30 Dec 2026). Its words: ChatPlace keys ui.chat.menu and ui.chat.menuTip. */
public final class WindowMenu {
  private WindowMenu() { }

  /** Adds the menu to {@code mb}, before {@code beforeTitle} (Help) when that menu is there, else at the end. */
  public static JMenu install(JMenuBar mb, String title, String noneText, String beforeTitle) {
    for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null && title.equals(m.getText())) return m; }
    JMenu menu = new JMenu(title);
    menu.addMenuListener(new MenuListener() {
      @Override public void menuSelected(MenuEvent e) { fill(menu, noneText); }
      @Override public void menuDeselected(MenuEvent e) { }
      @Override public void menuCanceled(MenuEvent e) { }
    });
    fill(menu, noneText);   // the Mac's own menu bar shows what the menu holds before it fires menuSelected
    int at = -1;
    for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null && beforeTitle != null && beforeTitle.equals(m.getText())) at = i; }
    if (at < 0) mb.add(menu); else mb.add(menu, at);
    mb.revalidate();
    return menu;
  }

  /** The windows worth listing: showing, with a title. */
  public static List<Window> open() {
    List<Window> out = new ArrayList<>();
    for (Window w : Window.getWindows()) {
      if (!w.isDisplayable() || !w.isVisible()) continue;
      String t = title(w);
      if (t == null || t.trim().isEmpty()) continue;
      if ("ccue.chatWindow".equals(w.getName())) continue;   // the chat has its own entry, at the top
      out.add(w);
    }
    out.sort(Comparator.comparing(w -> title(w).toLowerCase(java.util.Locale.ROOT)));
    return out;
  }

  static String title(Window w) {
    if (w instanceof Frame) return ((Frame) w).getTitle();
    if (w instanceof Dialog) return ((Dialog) w).getTitle();
    return null;
  }

  static void fill(JMenu menu, String noneText) {
    menu.removeAll();
    if (ChatPlace.installed()) {   // first, always: the chat, wherever it sits (a docked chat has no window to list)
      int n = ChatPlace.minimised() ? ChatPlace.unread() : 0;   // put away: how much came in meanwhile
      JMenuItem chat = new JMenuItem(n > 0 ? ChatPlace.t("ui.chat.titleNew", n) : ChatPlace.t("ui.chat.menu"));
      chat.setToolTipText(ChatPlace.t("ui.chat.menuTip"));
      chat.setEnabled(ChatPlace.available());
      chat.addActionListener(e -> ChatPlace.show());
      menu.add(chat); menu.addSeparator();
    }
    List<Window> ws = open();
    if (ws.isEmpty()) { JMenuItem none = new JMenuItem(noneText); none.setEnabled(false); menu.add(none); return; }
    for (Window w : ws) {
      String full = title(w);
      JMenuItem it = new JMenuItem(ccue.ui.WindowNames.menuName(full));   // cut at the end, never the middle (core v0.257.0)
      if (!full.equals(it.getText())) it.setToolTipText(full);
      it.addActionListener(e -> bringToFront(w));
      menu.add(it);
    }
  }

  public static void bringToFront(Window w) {
    if (w instanceof Frame && (((Frame) w).getExtendedState() & Frame.ICONIFIED) != 0)
      ((Frame) w).setExtendedState(((Frame) w).getExtendedState() & ~Frame.ICONIFIED);
    w.setVisible(true);
    w.toFront();
    w.requestFocus();
  }
}
