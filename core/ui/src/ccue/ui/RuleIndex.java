package ccue.ui;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.swing.JPopupMenu;

/**
 * The scenario browser's filter by special rule type (Mark, 23 Nov 2026: "a filter for scenarios by special rule type
 * (might be a long list, so nested menu may be needed)"; core standard "The scenario browser"). A scenario's types are
 * the rule keys it plays under, supplied by the game; each falls in one category ({@link #CATS}: Victory, Command and
 * cards, Leaders, Combat, Movement, Terrain and works, Unit types and armies, Set-up and arrivals, Other) by the
 * property {@code ruletype.cat.KEY} when the game has one, else by the game's keyword table tried in order; its name is
 * {@code ruletype.KEY}, or the key in words. The menu is {@link NestedFilterMenu}.
 *
 * <p>Words the game supplies: {@code ui.browser.rules.any}, {@code ui.browser.rules.anyOf} ({0} a category's name) and
 * {@code ui.browser.rules.cat.<category>} for each of {@link #CATS}. Lifted from CCA UE's RuleTypes (0.1.154) in core
 * v0.58.0; the keys and the keyword table stay the game's.
 *
 * @param <S> the game's scenario type
 */
public final class RuleIndex<S> {
  public static final String[] CATS = { "victory", "command", "leaders", "combat", "movement", "terrain", "units", "setup", "other" };
  private final Function<S, Set<String>> types;
  private final Map<String, Pattern> match;
  private final Function<String, String> raw;
  private final Strings t;

  /**
   * @param types a scenario's rule types (its keys), in its own order
   * @param match the game's keyword table: category to the pattern its keys match, tried in order (a key matching none
   *              is "other")
   * @param raw   the game's string lookup without a fallback (null when the key is missing): {@code ruletype.*}
   * @param t     the game's strings with arguments
   */
  public RuleIndex(Function<S, Set<String>> types, Map<String, Pattern> match, Function<String, String> raw, Strings t) {
    this.types = types; this.match = new LinkedHashMap<>(match); this.raw = raw; this.t = t;
  }

  public Set<String> of(S s) { return types.apply(s); }
  /** A type's category ({@link #CATS}). */
  public String category(String key) {
    String c = raw.apply("ruletype.cat." + key);
    if (c != null) return c;
    for (Map.Entry<String, Pattern> e : match.entrySet()) if (e.getValue().matcher(key).find()) return e.getKey();
    return "other";
  }
  /** A type's name: ruletype.KEY, or the key in words ("LEADER_MOVE2" -> "Leader move 2"). */
  public String label(String key) {
    String l = raw.apply("ruletype." + key);
    if (l != null) return l;
    String w = key.toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("([a-z])([0-9])", "$1 $2").trim();
    return w.isEmpty() ? key : Character.toUpperCase(w.charAt(0)) + w.substring(1);
  }
  public String categoryLabel(String cat) { return t.t("ui.browser.rules.cat." + cat); }

  /** Every type the scenarios play under, by category (in {@link #CATS} order), each with how many scenarios have it. */
  public Map<String, SortedMap<String, Integer>> index(Collection<S> all) {
    Map<String, SortedMap<String, Integer>> m = new LinkedHashMap<>();
    for (String c : CATS) m.put(c, new TreeMap<>());
    for (S s : all) for (String k : of(s)) m.computeIfAbsent(category(k), x -> new TreeMap<>()).merge(k, 1, Integer::sum);
    m.values().removeIf(Map::isEmpty);
    return m;
  }
  /** Does a scenario match the filter: "" any; "cat:victory" any rule of that category; else the type key itself. */
  public boolean matches(S s, String filter) {
    if (filter == null || filter.isEmpty()) return true;
    if (filter.startsWith("cat:")) { String c = filter.substring(4); for (String k : of(s)) if (category(k).equals(c)) return true; return false; }
    return of(s).contains(filter);
  }
  /** What the filter's button says. */
  public String filterText(String filter) {
    if (filter == null || filter.isEmpty()) return t.t("ui.browser.rules.any");
    if (filter.startsWith("cat:")) return t.t("ui.browser.rules.anyOf", categoryLabel(filter.substring(4)));
    return label(filter);
  }
  /** The filter's menu over these scenarios. */
  public JPopupMenu menu(Collection<S> all, String current, Consumer<String> onPick) {
    return NestedFilterMenu.build(index(all), this::categoryLabel, this::label, t.t("ui.browser.rules.any"),
        c -> t.t("ui.browser.rules.anyOf", c), current, onPick);
  }
}
