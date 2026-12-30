package ccue.ui;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The module's Settings tabs, the same four in every UE game, in this order (docs/standards.md, "Settings in four tabs";
 * Mark, 13 Nov 2026: "manual options should be on a separate Settings tab"; the four confirmed for every game, 30 Dec
 * 2026). A game registers each of its preferences under {@link #name}; the words are core's keys, which the game copies
 * into its strings (Napoleonics' own keys, so its tabs do not change).
 */
public final class SettingsTabs {
  private SettingsTabs() { }

  /** The four tabs, in order. */
  public enum Tab {
    /** The look, local to each player, applied at session start; never in the game, its save or its log. */
    DISPLAY("ui.prefs.tabUi"),
    /** Manual play: Click-o-Matic, Manual hints and hover (core "Play levels are core"). */
    MANUAL("ui.prefs.tabManual"),
    /** What each new game starts with, in the chooser's order. */
    SETUP("ui.prefs.tabGame"),
    /** Logs folder, saved games folder, Quick setup answers, restore defaults. */
    SYSTEM("ui.prefs.tabSystem");
    public final String key;
    Tab(String key) { this.key = key; }
  }

  /** The tabs in their standard order. */
  public static final List<Tab> ORDER = Collections.unmodifiableList(Arrays.asList(Tab.values()));

  /** The English words. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.prefs.tabUi", "Game Display");
    m.put("ui.prefs.tabManual", "Game Manual");
    m.put("ui.prefs.tabGame", "Game Setup");
    m.put("ui.prefs.tabSystem", "Game System");
    EN = Collections.unmodifiableMap(m);
  }

  /** The tab's name in the game's words ({@code t}: the game's strings; English when it lacks the key). */
  public static String name(Tab tab, Function<String, String> t) {
    String s = t == null ? null : t.apply(tab.key);
    return s == null || s.isEmpty() || s.equals(tab.key) ? EN.get(tab.key) : s;
  }
}
