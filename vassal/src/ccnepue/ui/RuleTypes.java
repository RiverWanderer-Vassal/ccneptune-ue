// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Scenario;
import java.util.*;

/**
 * The scenario browser's filter by special rule type (core standards "The scenario browser", as CCN UE's RuleTypes). A
 * scenario's types are the rules the engine plays from its text: its victory lines (exits, objectives, captures),
 * command lines, Leaders' placing, the crews and equipment its ships set up with (Corvus, marines, fire, towed
 * transports, sails), wind, terrain lines, reserves, and each scenario option. Each type is in one category; its name
 * is ruletype.KEY (a scenario option's ruletype.OPT_KEY). A scenario's free-text rule: lines are what the players read;
 * the types come from the lines that play them.
 *
 * Game-specific (the keys are this game's); the nested menu it fills (core NestedFilterMenu) is shared.
 */
final class RuleTypes {
  private RuleTypes() { }
  static final String[] CATS = { "victory", "command", "leaders", "ships", "weather", "terrain", "setup", "options", "other" };
  /** Each scenario line keyword that makes a special rule, and its category; the other keywords are the set-up itself. */
  static final Map<String, String> CAT = new HashMap<>();
  static void cat(String c, String... keys) { for (String k : keys) CAT.put(k, c); }
  static {
    cat("victory", "exit", "hold", "capture", "losewith", "champions", "campraid");
    cat("command", "handgrow", "bannercards");
    cat("leaders", "placeleaders");
    cat("ships", "corvus", "marines", "fire", "transport", "el", "nv", "sails", "masts");
    cat("weather", "wind");
    cat("terrain", "impassable", "scalable", "hillalso", "nomounted");
    cat("setup", "reserve");
  }
  /** Unit-line flags that make a special rule of their own (in CAT): the ships' crews and equipment (spec section 4). */
  static final String[] UNIT_FLAGS = { "corvus", "marines", "fire", "transport", "el", "nv", "sails", "masts" };

  static final Map<Scenario, Set<String>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
  /** The rule types of a scenario (its keys), in the order of its text. */
  static Set<String> of(Scenario s) {
    Set<String> c = CACHE.get(s); if (c != null) return c;
    Set<String> t = new LinkedHashSet<>();
    if (s.source != null) for (String line : s.source.split("\n")) {
      line = line.trim();
      int i = line.indexOf(':'); if (i <= 0 || line.startsWith("#")) continue;
      String k = line.substring(0, i).trim(); if (!k.matches("[a-z]+")) continue;
      String v = line.substring(i + 1).trim();
      if (k.equals("unit")) { for (String f : UNIT_FLAGS) if ((" " + v + " ").contains(" " + f + " ")) t.add(f.equals("masts") ? "SAILS" : f.toUpperCase(Locale.ROOT)); }
      else if (k.equals("option")) { for (String w : v.split("\\s+")) if (!w.isEmpty()) t.add("OPT:" + w); }
      else if (CAT.containsKey(k)) t.add(k.toUpperCase(Locale.ROOT));
    }
    t = Collections.unmodifiableSet(t); CACHE.put(s, t); return t;
  }
  /** A type's category ({@link #CATS}). */
  static String category(String key) {
    if (key.startsWith("OPT:")) return "options";
    String c = CAT.get(key.toLowerCase(Locale.ROOT));
    return c == null ? "other" : c;
  }
  /** A type's name: ruletype.KEY (a scenario option: ruletype.OPT_KEY), or the key in words. */
  static String label(String key) {
    String k = key.startsWith("OPT:") ? "OPT_" + key.substring(4) : key;
    if (I18n.has("ruletype." + k)) return I18n.t("ruletype." + k);
    String w = (key.startsWith("OPT:") ? key.substring(4) : key).toLowerCase(Locale.ROOT).replace('_', ' ').trim();
    return w.isEmpty() ? key : Character.toUpperCase(w.charAt(0)) + w.substring(1);
  }
  static String categoryLabel(String cat) { return I18n.t("ui.browser.rules.cat." + cat); }

  /** Every type the scenarios play under, by category (in {@link #CATS} order), each with how many scenarios have it. */
  static Map<String, SortedMap<String, Integer>> index(Collection<Scenario> all) {
    Map<String, SortedMap<String, Integer>> m = new LinkedHashMap<>();
    for (String c : CATS) m.put(c, new TreeMap<>());
    for (Scenario s : all) for (String k : of(s)) m.computeIfAbsent(category(k), x -> new TreeMap<>()).merge(k, 1, Integer::sum);
    m.values().removeIf(Map::isEmpty);
    return m;
  }
  /** Does a scenario match the filter: "" any; "cat:victory" any rule of that category; else the type key itself. */
  static boolean matches(Scenario s, String filter) {
    if (filter == null || filter.isEmpty()) return true;
    if (filter.startsWith("cat:")) { String c = filter.substring(4); for (String k : of(s)) if (category(k).equals(c)) return true; return false; }
    return of(s).contains(filter);
  }
  /** What the filter's button says. */
  static String filterText(String filter) {
    if (filter == null || filter.isEmpty()) return I18n.t("ui.browser.rules.any");
    if (filter.startsWith("cat:")) return I18n.t("ui.browser.rules.anyOf", categoryLabel(filter.substring(4)));
    return label(filter);
  }
}
