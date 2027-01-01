package ccue.vassal;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JSeparator;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import VASSAL.tools.menu.ChildProxy;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;
import VASSAL.tools.menu.MenuProxy;

/**
 * The module's Help and Tools menus, built the same way in every UE game (core standards "Help menu" and "Module
 * utilities in Tools"; the 30 Dec 2026 review found the five games' menus had drifted apart: Mark, "that should also be
 * in the help menu when the game is active... antother core standard gotten lost ??").
 *
 * <p>The game says what it has for each place, in its own words; core puts them in the standard order. A place the game
 * leaves empty is left out. Where an order is still Mark's to rule on, it is one setting here ({@link Help#order},
 * {@link Help#scenarioPageInCommunity}) so the ruling is one line in core.
 *
 * <pre>
 *   ModuleMenus.Help h = new ModuleMenus.Help();
 *   h.menu(Place.RULES, rulesMenu);
 *   h.item(Place.PLAYER_AIDS, t("ui.module.menuPlayerAids"), () -&gt; PlayerAids.show(owner));
 *   h.links(Place.COMMUNITY, t("ui.module.menuCommunity"), new String[][] { { "commandsandcolors.net", url }, ... });
 *   h.about(aboutTitle, this::showAbout);
 *   h.install();
 * </pre>
 */
public final class ModuleMenus {
  private ModuleMenus() { }

  /** Help's places, in the standard order (standards.md, "Help menu"). */
  public enum Place {
    /** Rules ›: every rule book the module links. */
    RULES,
    /** This scenario's page (CCN: on commandsandcolors.net), below Rules unless {@link Help#scenarioPageInCommunity}. */
    SCENARIO_PAGE,
    /** Ask AI › (core AiNotebooks). */
    ASK_AI,
    /** Player Aids (core AidViewer). */
    PLAYER_AIDS,
    /** The game's own aids (CCN: Board colours; CCA: Battle notes). */
    OWN_AIDS,
    /** The Guest's own: the welcome again, the tutorial (only in a Guest build). */
    GUEST,
    /** Community ›: the game's page on commandsandcolors.net, Rules FAQ, BGG, the Vassal module forum. */
    COMMUNITY,
    /** Submit ›: a scenario, a variation, a feature request (core's report window as a request). */
    SUBMIT,
    /** Game results (parked; only where the game switches it on). */
    RESULTS,
    /** Report an issue… */
    REPORT,
    /** Privacy… */
    PRIVACY,
    /** Update this module… (released builds). */
    UPDATE
  }

  /** The standard order of Help's places. */
  public static final List<Place> HELP_ORDER = Collections.unmodifiableList(Arrays.asList(Place.values()));

  /** Vassal's menu section for the module's Help entries (above Vassal's own Help items). */
  public static final String HELP_SECTION = "Documentation.Module";

  /** The Help menu: what the game has for each place, put in the standard order by {@link #install}. */
  public static final class Help {
    private final Map<Place, List<ChildProxy<?>>> at = new EnumMap<>(Place.class);
    private List<Place> order = HELP_ORDER;
    private boolean pageInCommunity = true;
    private String aboutTitle; private Runnable about;
    private Consumer<ChildProxy<?>> sink;

    /** Another order of the places (a place left out of {@code o} is not shown). Default {@link #HELP_ORDER}. */
    public Help order(List<Place> o) { order = new ArrayList<>(o); return this; }
    /** The scenario's page as the first entry of Community › (default; Mark, 30 Dec 2026: "Community - providing that
     *  it is also offered as a button on the game finish as \"log result\""), or false for its own entry below Rules
     *  (Napoleonics until its game-finish Log result button is approved: it owes the standard). */
    public Help scenarioPageInCommunity(boolean b) { pageInCommunity = b; return this; }

    /** An entry at {@code place}, after any already there. Returns its action, so the game can grey it (a menu is
     *  built once and greyed, never rebuilt: standards "Unavailable menu items"). */
    public Action item(Place place, String label, Runnable run) { return item(place, label, null, run); }
    /** An entry with a tooltip. */
    public Action item(Place place, String label, String tip, Runnable run) {
      Action a = action(label, tip, run);
      add(place, new MenuItemProxy(a));
      return a;
    }
    /** A submenu (or any Vassal menu proxy the game made, such as Rules › or Ask AI ›) at {@code place}. */
    public Help menu(Place place, ChildProxy<?> m) { if (m != null) add(place, m); return this; }
    /** A submenu of web links: each {label, https address}. */
    public MenuProxy links(Place place, String label, String[][] links) {
      MenuProxy m = new MenuProxy(label);
      for (String[] l : links) m.add(new MenuItemProxy(action(l[0], null, () -> VASSAL.tools.BrowserSupport.openURL(l[1]))));
      add(place, m);
      return m;
    }
    /** A submenu of entries: each label with what it does. */
    public MenuProxy submenu(Place place, String label, List<String> labels, List<Runnable> runs) {
      MenuProxy m = new MenuProxy(label);
      for (int i = 0; i < labels.size(); i++) m.add(new MenuItemProxy(action(labels.get(i), null, runs.get(i))));
      add(place, m);
      return m;
    }
    /** About ‹module›, where the system puts it (core {@link ModuleAbout}): installed last. */
    public Help about(String title, Runnable show) { aboutTitle = title; about = show; return this; }

    private void add(Place p, ChildProxy<?> c) { at.computeIfAbsent(p, k -> new ArrayList<>()).add(c); }

    /** The entries in the order they will be shown (tests). */
    public List<ChildProxy<?>> entries() {
      List<ChildProxy<?>> out = new ArrayList<>();
      List<ChildProxy<?>> page = at.getOrDefault(Place.SCENARIO_PAGE, Collections.emptyList());
      for (Place p : order) {
        if (p == Place.SCENARIO_PAGE && pageInCommunity && at.containsKey(Place.COMMUNITY)) continue;
        List<ChildProxy<?>> l = at.get(p);
        if (l == null) continue;
        if (p == Place.COMMUNITY && pageInCommunity && !page.isEmpty()) {
          for (ChildProxy<?> c : l) {
            if (c instanceof MenuProxy) {   // the page first in the Community menu
              MenuProxy m = (MenuProxy) c;
              for (int i = page.size() - 1; i >= 0; i--) m.insert(page.get(i), 0);
              page = Collections.emptyList();
            }
          }
        }
        out.addAll(l);
      }
      return out;
    }

    /** Where the entries go: Vassal's Help section (default), or a test's list. */
    public Help sink(Consumer<ChildProxy<?>> s) { sink = s; return this; }

    /** Adds the entries to Vassal's Help menu in order, then About. Call once, after the module's strings are loaded
     *  (a label made earlier shows its key). */
    public void install() {
      Consumer<ChildProxy<?>> s = sink != null ? sink : c -> MenuManager.getInstance().addToSection(HELP_SECTION, c);
      for (ChildProxy<?> c : entries()) s.accept(c);
      if (about != null && sink == null) ModuleAbout.install(aboutTitle, about);
    }
  }

  /** The module's utilities in Vassal's Tools menu, below its dividing line, with the Vassal entries the modules do
   *  not use hidden (standards "Module utilities in Tools"). */
  /** The words of {@link Tools#startHereAsNew} in English; games copy them into every language. */
  public static final Map<String, String> PREVIEW_EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.first.preview", "Start here as a new player");
    m.put("ui.first.previewTip", "The Start Screen as a new player sees it, with Start here open, for this session only. Nothing is saved.");
    PREVIEW_EN = Collections.unmodifiableMap(m);
  }
  public static final class Tools {
    private final List<JMenuItem> items = new ArrayList<>();

    /** An entry, in the order added (Start Screen first, by the standard). Returns it, so the game can grey it. */
    public JMenuItem item(String label, String tip, Runnable run) {
      JMenuItem it = new JMenuItem(label);
      if (tip != null) it.setToolTipText(tip);
      it.addActionListener(e -> run.run());
      items.add(it);
      return it;
    }
    /** Make a Game Report… with core's words ({@code t}: the game's strings, which copy core's
     *  {@link ccue.ui.StartStrings} keys {@code tools.gameReport}, {@code tools.gameReportTip}; Mark, 30 Dec 2026). */
    public JMenuItem gameReport(java.util.function.Function<String, String> t, Runnable run) { return item(t.apply("tools.gameReport"), t.apply("tools.gameReportTip"), run); }
    /** Start here as a new player (from CCN UE; core v0.225.0, every full build): the Start Screen as a new player sees
     *  it, with Start here open, for this session only; nothing is saved. Words {@code ui.first.preview}, {@code
     *  ui.first.previewTip} ({@link #PREVIEW_EN}); the game shows its Start Screen with {@link ccue.ui.StartHere} open and
     *  treats the player as new until the module closes. */
    public JMenuItem startHereAsNew(java.util.function.Function<String, String> t, Runnable run) { return item(t.apply("ui.first.preview"), ccue.ui.Tip.wrap(t.apply("ui.first.previewTip")), run); }
    /** A ready-made entry (a submenu, say). */
    public Tools add(JMenuItem it) { items.add(it); return this; }
    /** The entries (tests). */
    public List<JMenuItem> items() { return Collections.unmodifiableList(items); }

    /** Vassal's Tools menu on {@code mb}, or null. */
    public static JMenu find(JMenuBar mb) {
      if (mb == null) return null;
      String name;
      try { name = VASSAL.i18n.Resources.getString("General.tools"); } catch (RuntimeException e) { return null; }
      for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null && name.equals(m.getText())) return m; }
      return null;
    }

    /** Puts the entries into Vassal's Tools menu on {@code mb} (once: nothing happens if the first is already there),
     *  after its last dividing line, and hides Vassal's unused entries now and each time the menu opens (Vassal
     *  builds the menu itself). Returns the menu, or null when there is none. */
    public JMenu install(JMenuBar mb) {
      JMenu tools = find(mb);
      if (tools == null) return null;
      return install(tools);
    }

    /** As {@link #install(JMenuBar)}, into a given menu. */
    public JMenu install(JMenu tools) {
      if (!items.isEmpty()) {
        String first = items.get(0).getText();
        for (int i = 0; i < tools.getItemCount(); i++) if (tools.getItem(i) != null && first.equals(tools.getItem(i).getText())) return tools;
      }
      int at = -1;
      for (int i = tools.getMenuComponentCount() - 1; i >= 0; i--) if (tools.getMenuComponent(i) instanceof JSeparator) { at = i + 1; break; }
      if (at < 0) { tools.addSeparator(); for (JMenuItem it : items) tools.add(it); }
      else for (JMenuItem it : items) tools.insert(it, at++);
      hideVassalTools(tools);
      tools.addMenuListener(new MenuListener() {
        @Override public void menuSelected(MenuEvent e) { hideVassalTools(tools); }
        @Override public void menuDeselected(MenuEvent e) { }
        @Override public void menuCanceled(MenuEvent e) { }
      });
      return tools;
    }
  }

  /** Vassal's Tools entries the modules do not use (Load Continuation, the old load, Refresh Counters, Debug Window,
   *  Component type, Refresh): hidden, not removed (Vassal may look for them), with no stray dividing lines. */
  public static void hideVassalTools(JMenu tools) {
    Set<String> hide = new HashSet<>();
    for (String k : new String[] { "GameState.load_continuation", "GameState.load_game_old", "GameRefresher.refresh_counters", "Debug.show_debug_window", "Debug.component_type", "General.refresh" })
      try { hide.add(VASSAL.i18n.Resources.getString(k).trim()); } catch (RuntimeException e) { }
    for (int i = 0; i < tools.getItemCount(); i++) {
      JMenuItem m = tools.getItem(i); if (m == null || m.getText() == null) continue;
      String t = m.getText().trim();
      if (hide.contains(t) || t.startsWith("Refresh") || t.toLowerCase(Locale.ROOT).contains("debug window")) m.setVisible(false);
    }
    boolean seen = false; Component last = null;
    for (int i = 0; i < tools.getMenuComponentCount(); i++) {
      Component c = tools.getMenuComponent(i);
      if (c instanceof JSeparator) { c.setVisible(seen && !(last instanceof JSeparator)); if (c.isVisible()) last = c; }
      else if (c.isVisible()) { seen = true; last = c; }
    }
  }

  static Action action(String label, String tip, Runnable run) {
    AbstractAction a = new AbstractAction(label) {
      @Override public void actionPerformed(ActionEvent e) { run.run(); }
    };
    if (tip != null) a.putValue(Action.SHORT_DESCRIPTION, tip);
    return a;
  }
}
