package ccue.ui;

import java.util.*;
import java.util.function.BiFunction;

/**
 * How a hover, tour or report names terrain that a scenario's special rule changes (docs/standards.md, "Terrain a special
 * rule changes is described by that rule"; Mark, 31 Dec 2026: "rivers made fordable, can just be called fordable river ...
 * unless the special rule goes beyond that simple substition").
 *
 * <p>Three cases, by what the game supplies for a hex:
 * <ul>
 * <li><b>Plain swap</b> (the rule makes one tile play exactly as another of the game's tiles): the game simply gives that
 *     tile; {@link #of} with no rule name and no changed effect returns the tile's own name.</li>
 * <li><b>Named by the rule</b> (the rule gives the terrain a name of its own, "town ditch"): the rule's name is the title,
 *     and a small line ties it back to the rule book: "Plays as Fordable River".</li>
 * <li><b>Effect changed, no new name</b> (fords that don't stop movement, impassable hills): the usual name stays, marked
 *     "In this battle", and the game shows the changed effect.</li>
 * </ul>
 * No game types: the game gives names already in the player's language. The name belongs only to the hexes the rule
 * covers, so a ditch and an ordinary river can sit in the same battle.
 */
public final class TerrainByRule {
  private TerrainByRule() { }

  /** What a hover shows for one hex: its title and, when there is one, the small line under it. */
  public static final class Shown {
    public final String title, note;
    Shown(String title, String note) { this.title = title; this.note = note; }
    @Override public String toString() { return note == null ? title : title + " (" + note + ")"; }
  }

  /**
   * The words for one hex. {@code tile}: the ordinary name of the tile it plays as ("Fordable River"); {@code ruleName}:
   * the special rule's own name for it ("Town ditch"), or null; {@code effectChanged}: whether the rule changes the effect
   * beyond what that tile does. {@code text} looks a key up in the player's language (null, or the key itself: English).
   */
  public static Shown of(String tile, String ruleName, boolean effectChanged, BiFunction<String, Object[], String> text) {
    if (ruleName != null && !ruleName.trim().isEmpty() && !ruleName.trim().equalsIgnoreCase(tile))
      return new Shown(ruleName.trim(), t(text, effectChanged ? "ui.terrainRule.playsAsChanged" : "ui.terrainRule.playsAs", tile));
    if (effectChanged) return new Shown(tile, t(text, "ui.terrainRule.thisBattle"));
    return new Shown(tile, null);
  }

  static String t(BiFunction<String, Object[], String> text, String key, Object... args) {
    String s = text == null ? null : text.apply(key, args);
    if (s != null && !s.equals(key)) return s;
    String en = EN.getOrDefault(key, key);
    return args.length == 0 ? en : java.text.MessageFormat.format(en.replace("'", "''"), args);
  }

  /** The words in English (keys {@code ui.terrainRule.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.terrainRule.playsAs", "Plays as {0}");
    m.put("ui.terrainRule.playsAsChanged", "Plays as {0}, changed in this battle");
    m.put("ui.terrainRule.thisBattle", "In this battle");
    EN = Collections.unmodifiableMap(m);
  }
}
