// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.util.*;
import javax.swing.*;

/**
 * The More… menu's in-game rules items (from CCN UE; core v0.225.0, every game): "Optional rules ▸", the optional rules
 * that may change during a game, each a tick that changes it as a logged override with the player's reason (online the
 * other player must agree); and "Catch-up: X completes its last turn", which lets the side whose turn has just ended
 * finish what its last card still allowed, until the other side plays its card (greyed when nothing is left to do). The
 * game's engine decides which options may change and what catching up allows; core makes the items and their words.
 */
public final class InGameRules {
  private InGameRules() {}
  public interface Host {
    String t(String key, Object... args);
    /** The options that may change in this game, in menu order (ids). */
    List<String> changeable();
    String label(String option);
    boolean on(String option);
    /** Ask for the change (the game takes the reason, logs the override, asks online). */
    void change(String option, boolean to);
    /** The side that may catch up, as the player reads it, or null for no game. */
    String catchUpSide();
    /** Whether there is anything left for it to do, and this player plays it. */
    boolean catchUpPossible();
    void catchUp();
  }

  /** The Optional rules submenu, or null when no option may change. */
  public static JMenu optionalRules(Host h) {
    List<String> opts = h.changeable(); if (opts == null || opts.isEmpty()) return null;
    JMenu m = new JMenu(h.t("ui.panel.optionalRules"));
    m.setToolTipText(Tip.wrap(h.t("ui.panel.optionalRulesTip")));
    for (String o : opts) {
      boolean now = h.on(o);
      JCheckBoxMenuItem it = new JCheckBoxMenuItem(h.label(o), now);
      it.addActionListener(e -> h.change(o, !now));
      m.add(it);
    }
    return m;
  }
  /** The Catch-up item, or null for no game. */
  public static JMenuItem catchUp(Host h) {
    String side = h.catchUpSide(); if (side == null) return null;
    JMenuItem it = new JMenuItem(h.t("ui.panel.catchUp", side));
    boolean ok; try { ok = h.catchUpPossible(); } catch (RuntimeException e) { ok = false; }
    it.setEnabled(ok);
    it.setToolTipText(Tip.wrap("<html><body style='width:360px'>" + h.t("ui.panel.catchUpTip", side) + "</body></html>"));
    it.addActionListener(e -> h.catchUp());
    return it;
  }
  /** Both, added to a menu in the standard order (Optional rules, then Catch-up). */
  public static void addTo(JComponent menu, Host h) {
    JMenu r = optionalRules(h); if (r != null) menu.add(r);
    JMenuItem c = catchUp(h); if (c != null) menu.add(c);
  }

  /** The words in English; games copy them into every language (a game may word catchUpTip for its own cards). */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.panel.optionalRules", "Optional rules");
    m.put("ui.panel.optionalRulesTip", "Change an optional rule during the game. It is logged as an override, with your reason, and online your opponent must agree.");
    m.put("ui.panel.catchUp", "Catch-up: {0} completes its last turn");
    m.put("ui.panel.catchUpTip", "Until the other side plays its card: order, move and battle with what {0} was still entitled to under its last card (nothing ordered, moved or battling twice). Anything the module cannot reconstruct stays as it is now.");
    EN = Collections.unmodifiableMap(m);
  }
}
