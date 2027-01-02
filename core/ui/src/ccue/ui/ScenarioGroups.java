package ccue.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/**
 * The scenario browser's grouping (core standard "The scenario browser", Filters: "group by game box / designer (GMT's
 * scenarios under their box in box order, community scenarios under their designer, the player's own under My
 * scenarios)"), as CCN UE and CCA UE 0.1.154 order it, so every UE module lists its scenarios in the same order:
 * <ol>
 * <li>GMT's boxes in the game's box order (the base game, then each expansion in order), named as GMT names them, with
 *     "Base Game" for the base box (core standard "Find a copy, and Base Game": never "Core Game");</li>
 * <li>any other GMT collection (magazines, promotional scenarios), alphabetical;</li>
 * <li>community scenarios under their designer, alphabetical, each heading marked ✎;</li>
 * <li>the player's own scenarios (Save scenario) last, under My scenarios.</li>
 * </ol>
 * A key sorts in that order and carries its heading: sort the list by {@link #boxKey} (then by code) and head each group
 * with {@link #label}. The year grouping is by century ({@link #yearKey}, {@link #yearLabel}); the army grouping is
 * the game's own (its army names). No game types (lifted from CCA UE's ScenarioBrowser in core v0.58.0).
 */
public final class ScenarioGroups {
  /** The browser's groupings, in the order of its "Group by" choice. */
  public static final int BY_BOX = 0, BY_ARMY = 1, BY_YEAR = 2;
  /**
   * By tournament (Mark, 30 Dec 2026, core): each tournament a heading, its rounds' battles under it in round order,
   * each entry with the tournament's settings ({@code ccue.tournament.Schedule.locks}). A battle may appear in several
   * tournaments and rounds; its own place under the other groupings is unchanged. Games add it as their 4th choice.
   */
  public static final int BY_TOURNAMENT = 3;
  /**
   * Recently played (Mark, 2 Jan 2027, core): the last {@link RecentlyPlayed#LIMIT} different scenarios started, newest
   * first, under one heading ({@code ui.recent.group}), narrowed by the other filters; greyed with nothing played.
   * Games add it as the last choice.
   */
  public static final int BY_RECENT = 4;
  static final char SEP = '\u0001';
  static final String COMMUNITY_MARK = "✎ ";
  private final List<String> boxes;

  /** @param boxesInOrder GMT's boxes in the game's box order, as its scenarios' {@code collection:} lines name them
   *  (matched without case, at the start of the collection, after any "GMT "; "Core Game" is read as "Base Game"). */
  public ScenarioGroups(String... boxesInOrder) {
    List<String> b = new ArrayList<>();
    for (String s : boxesInOrder) b.add(norm(boxName(s)));
    boxes = b;
  }
  public List<String> boxes() { return new ArrayList<>(boxes); }

  /**
   * The group key of a scenario grouped by box or designer.
   * @param collection its {@code collection:} line
   * @param designer   its community designer ({@link #designer}), or null for a GMT scenario
   * @param mine       the "My scenarios" heading when it is one of the player's own, else null
   */
  public String boxKey(String collection, String designer, String mine) {
    if (mine != null) return "4" + SEP + mine;
    if (designer != null) return "3" + SEP + COMMUNITY_MARK + designer;
    String name = boxName(collection), n = norm(name);
    for (int i = 0; i < boxes.size(); i++) if (n.startsWith(boxes.get(i))) return String.format(Locale.ROOT, "0%03d", i) + SEP + name;
    return "1" + SEP + name;
  }
  /** The order of a box's key among the others: 0 GMT box in order, 1 other GMT, 3 community, 4 the player's own. */
  public static int rank(String key) { return key == null || key.isEmpty() ? 9 : key.charAt(0) - '0'; }
  /** The heading a key stands for. */
  public static String label(String key) { int i = key.indexOf(SEP); return i < 0 ? key : key.substring(i + 1); }

  /** A GMT collection's name as the browser shows it: "Base Game" for the base box ("Core Game" and "GMT Base Game"
   *  alike), any leading "GMT " dropped. */
  public static String boxName(String collection) {
    String c = collection == null ? "" : collection.trim();
    if (c.regionMatches(true, 0, "GMT ", 0, 4)) c = c.substring(4).trim();
    if (c.regionMatches(true, 0, "Core Game", 0, 9)) c = "Base Game" + c.substring(9);
    return c;
  }
  /**
   * A community scenario's designer, or null for a GMT scenario: the {@code designer:} line when there is one,
   * else from the collection: "Community scenarios (commandsandcolors.net): Matteo Finotto (MF)" (CCA), "Minakami Yuki
   * (community)" (CCSB), or "Community" itself when it names nobody.
   */
  public static String designer(String collection, String designerLine) {
    String c = collection == null ? "" : collection.trim();
    if (!c.toLowerCase(Locale.ROOT).contains("community")) return null;
    if (designerLine != null && !designerLine.trim().isEmpty()) return designerLine.trim();
    int i = Math.max(c.lastIndexOf("): "), c.lastIndexOf("), "));
    if (i >= 0) return c.substring(i + 3).trim();
    String d = c.replaceAll("(?i)\\s*\\(community\\)\\s*$", "").trim();
    return d.isEmpty() ? c : d;
  }

  /** The year grouping's key: the century, "~" for no year; sorts in time order (BC before AD). */
  public static String yearKey(int year) { return year == 0 ? "~" : String.format(Locale.ROOT, "%06d", Math.floorDiv(year + 10000, 100) * 100); }
  /** A century's heading: "first year – last year", each written by the game ({@code yearText}); {@code other} for "~". */
  public static String yearLabel(String key, IntFunction<String> yearText, String other) {
    if (key.equals("~")) return other;
    int c0 = Integer.parseInt(key) - 10000;
    return (c0 < 0 ? yearText.apply(c0) : yearText.apply(Math.max(1, c0))) + " – " + yearText.apply(c0 + 99);
  }

  @Override public String toString() { return "ScenarioGroups" + Arrays.toString(boxes.toArray()); }
  static String norm(String s) { return s.toLowerCase(Locale.ROOT).trim(); }
}
