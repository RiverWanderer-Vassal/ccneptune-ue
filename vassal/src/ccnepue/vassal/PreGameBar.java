// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.awt.Window;
import javax.swing.JDialog;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/**
 * From Napoleonics (review of 30 Dec 2026: Neptune showed Vassal's buttons and the chat on the Start Screen). The toolbar off the battlefield (Mark, 9 Dec 2026: "seems out of place to present the game toolbar (dice etc) in
 * pre-game mode (Start or Scenario Browser screens)"; he chose "hide it, show a small pre-game bar"). While the Start
 * Screen, the scenario browser or nothing is showing, the game's own toolbar buttons (dice, hands, notes, options,
 * line of sight, zoom...) are hidden, since none of them can act on a battlefield that is not there, and a short
 * pre-game bar took their place (Player Aids, Display) until Mark dropped it (13 Dec 2026): now no toolbar shows
 * off the battlefield at all. Back to the game brings the game toolbar back. Vassal's own
 * buttons (Undo, the server) are not touched.
 *
 * Possibly core (cc-ue-core docs/seeding.md): it holds plain Swing components and a visibility rule, no game types.
 */
final class PreGameBar {
  private PreGameBar() { }
  /** The game toolbar's components (separators included), hidden off the battlefield. */
  static final List<Component> game = new ArrayList<>();
  /** The pre-game bar's components, shown only off the battlefield. */
  static final List<Component> pre = new ArrayList<>();
  /** Whether a game component would show on the battlefield now (the dice ribbon or Roll, the Special Window...). */
  static Predicate<Component> wanted = c -> true;
  /** Off the battlefield: the Start Screen, the browser or the empty window. On at start-up, before the first card. */
  static boolean on = true;

  /** Everything added to the toolbar from index from onwards is the game's. */
  static void markGame(JToolBar tb, int from) { toolbar = tb; for (int i = from; i < tb.getComponentCount(); i++) game.add(tb.getComponent(i)); }
  static void markPre(JToolBar tb, int from) { toolbar = tb; for (int i = from; i < tb.getComponentCount(); i++) pre.add(tb.getComponent(i)); }

  /** The card now showing in the module's window: "game" is the battlefield, anything else is pre-game. */
  static void card(String name) { set(!"game".equals(name)); }
  /* Off the battlefield (Mark, 12 Dec 2026: "I don't think we want the buttons, or the chat window on the start screen,
   * do we ?"; then "nor on the browser"): only the pre-game bar on the toolbar, Vassal's own buttons (Undo, Step, the
   * server) hidden too, and no chat, docked or in its own window. Both come back as they were on the battlefield. */
  static JToolBar toolbar;
  /** What the Start Screen hid that was showing: shown again when it goes. */
  static final List<Component> hiddenHere = new ArrayList<>();
  static final java.util.Map<javax.swing.JSplitPane, Integer> dividers = new java.util.HashMap<>();
  static void set(boolean offBoard) {
    on = offBoard;
    ccue.ui.ChatPlace.offBoard = offBoard;   // no chat here: the Window menu's Chat greyed, F4 does nothing (core v0.158.0)
    if (SwingUtilities.isEventDispatchThread()) apply(); else SwingUtilities.invokeLater(PreGameBar::apply);
  }
  /** Shows each part as the card and its own rule say; call again whenever a game part's own rule changes. */
  static void apply() {
    Container parent = null; boolean changed = false;
    for (Component c : game) { boolean v = !on && wanted.test(c); if (c.isVisible() != v) { c.setVisible(v); changed = true; } if (parent == null) parent = c.getParent(); }
    for (Component c : pre) { boolean v = false; if (c.isVisible() != v) { c.setVisible(v); changed = true; } if (parent == null) parent = c.getParent(); }
    changed |= startScreen();
    // no bar at all off the battlefield (Mark, 13 Dec 2026, of the pre-game Display… bar: "pointless. drop it. also drop
    // it from the browser screen"): the toolbar itself goes, so no empty strip is left; display settings stay in
    // Preferences and on the battlefield's own bar
    if (toolbar != null && toolbar.isVisible() == on) {
      toolbar.setVisible(!on); changed = true;
      Container tp = toolbar.getParent(); if (tp != null) { tp.revalidate(); tp.repaint(); }
    }
    if (changed && parent != null) { parent.revalidate(); parent.repaint(); }
  }

  /** Off the battlefield, hides Vassal's toolbar buttons and the chat (and remembers them); off it, shows them again. */
  static boolean startScreen() {
    boolean changed = false;
    if (on) {
      if (toolbar != null) for (Component c : toolbar.getComponents())
        if (!game.contains(c) && !pre.contains(c) && c.isVisible()) { c.setVisible(false); hiddenHere.add(c); changed = true; }
      for (Window w : Window.getWindows()) {
        if (!w.isShowing()) continue;
        Component box = named(w, "ccue.chatBox");
        if (box == null) continue;
        if (w instanceof JDialog) { w.setVisible(false); hiddenHere.add(w); changed = true; }   // the chat in its own window
        else if (box.isVisible()) {
          box.setVisible(false); hiddenHere.add(box); changed = true;
          Container p = box.getParent();
          if (p instanceof javax.swing.JSplitPane) { javax.swing.JSplitPane sp = (javax.swing.JSplitPane) p; dividers.put(sp, sp.getDividerSize()); sp.setDividerSize(0); }   // no bare divider
          if (p != null) { p.revalidate(); p.repaint(); }
        }
      }
    } else if (!hiddenHere.isEmpty()) {
      for (Component c : hiddenHere) { c.setVisible(true); Container p = c.getParent(); if (p != null) { p.revalidate(); p.repaint(); } }
      hiddenHere.clear(); changed = true;
      for (java.util.Map.Entry<javax.swing.JSplitPane, Integer> e : dividers.entrySet()) e.getKey().setDividerSize(e.getValue());
      dividers.clear();
    }
    return changed;
  }
  static Component named(Container c, String name) {
    if (name.equals(c.getName())) return c;
    for (Component k : c.getComponents()) {
      if (name.equals(k.getName())) return k;
      if (k instanceof Container) { Component f = named((Container) k, name); if (f != null) return f; }
    }
    return null;
  }
}
