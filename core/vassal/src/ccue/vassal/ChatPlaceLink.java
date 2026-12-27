package ccue.vassal;

import ccue.ui.ChatPlace;
import ccue.ui.Strings;
import VASSAL.build.GameModule;
import VASSAL.configure.StringEnumConfigurer;
import javax.swing.JComponent;

/**
 * Where the chat sits, in VASSAL (docs/standards.md, "Where the chat sits"; core v0.46.0): takes VASSAL's chat panel
 * from the module, gives the game the component to put in the window in place of its holder, and adds the choice to the
 * game's Preferences tab. The choice itself is kept by {@link ChatPlace} on this computer; the Preferences entry only
 * shows it and changes it.
 *
 * <pre>  JComponent root = ChatPlaceLink.install("ccaue", PREFS_TAB, I18n::t, holder);
 *  gm.getPlayerWindow().getControlPanel().add(root, BorderLayout.CENTER);</pre>
 */
public final class ChatPlaceLink {
  private ChatPlaceLink() {}

  /**
   * @param prefix the game's preferences prefix ("ccaue", "ccnue"): the place is kept in java.util.prefs node
   *               {@code <prefix>/chatPlace}; CCN's old chat window's place ({@code ccnue/chatWindow}) is carried over once
   * @param tab    the game's Preferences tab (null: no Preferences entry)
   */
  public static JComponent install(String prefix, String tab, Strings s, JComponent holder) {
    ChatPlace.prefsNode = prefix + "/chatPlace";
    carryOver(prefix);
    GameModule gm = GameModule.getGameModule();
    JComponent chat = gm == null ? null : gm.getChatter();
    JComponent root = ChatPlace.install(holder, chat, s);
    if (gm != null && chat != null && tab != null) {
      ChatPlace.Place[] all = ChatPlace.Place.values();
      String[] labels = new String[all.length];
      for (int i = 0; i < all.length; i++) labels[i] = ChatPlace.t("ui.chat.place." + all[i].name());
      String key = prefix + ".CHAT_PLACE";
      if (gm.getPrefs().getOption(key) == null) {
        StringEnumConfigurer pick = new StringEnumConfigurer(key, ChatPlace.t("ui.chat.place"), labels);
        gm.getPrefs().addOption(tab, pick);
        pick.setValue(labels[ChatPlace.place().ordinal()]);   // this computer's choice decides
        pick.addPropertyChangeListener(e -> { String v = pick.getValueString(); for (int i = 0; i < all.length; i++) if (labels[i].equals(v) || all[i].name().equals(v)) ChatPlace.setPlace(all[i]); });
        ChatPlace.onChange = p -> { String l = labels[p.ordinal()]; if (!l.equals(pick.getValueString())) pick.setValue(l); };
      }
    }
    return root;
  }

  /** CCN UE's chat window (before v0.46.0) kept its place in {@code <prefix>/chatWindow}: copied once. */
  static void carryOver(String prefix) {
    try {
      java.util.prefs.Preferences root = java.util.prefs.Preferences.userRoot();
      if (!root.nodeExists(prefix + "/chatWindow")) return;
      java.util.prefs.Preferences old = root.node(prefix + "/chatWindow"), now = root.node(ChatPlace.prefsNode);
      if (now.get("w", null) == null && old.get("w", null) != null) for (String k : new String[] { "x", "y", "w", "h" }) now.putInt(k, old.getInt(k, 0));
      old.removeNode();
    } catch (java.util.prefs.BackingStoreException | RuntimeException ignored) { }
  }
}
