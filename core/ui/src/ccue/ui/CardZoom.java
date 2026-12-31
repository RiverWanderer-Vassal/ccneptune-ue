package ccue.ui;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Enlarge cards on hover (Mark, 31 Dec 2026, on the card zoom setting: "add an auto-zoom setting, so that zoom is always
 * available when the card is at an unreadable size on screen. this becomes the new default"; then "zoom - yes happy").
 * One setting in every game, in place of the old on/off tick "Hover: enlarged cards":
 * <ul>
 * <li>{@link Mode#AUTO} (the default): hovering enlarges a card only when it is drawn too small to read on this screen
 *     (under {@link #READABLE_W} pixels wide), wherever it is: the hand, the card table, a prompt, the battlefield, a list.
 *     A card already readable shows nothing more.</li>
 * <li>{@link Mode#ALWAYS}: hovering enlarges every card smaller than the zoomed card ({@link CardSizes#ZOOM_W}).</li>
 * <li>{@link Mode#NEVER}: nothing enlarges.</li>
 * </ul>
 * Hover only: a card never enlarges by itself. Every player is moved to Automatic once ({@link #migrateOnce}), those who
 * had turned the old tick off included; they can still pick Never. A Tactician card's "?" help is not a zoom and shows
 * whatever the setting. Nothing here is any game's rules.
 */
public final class CardZoom {
  private CardZoom() {}
  public enum Mode { AUTO, ALWAYS, NEVER }
  /** The setting's choices in Settings' order. */
  public static final String[] MODES = { "AUTO", "ALWAYS", "NEVER" };
  /** A card narrower than this on screen is too small to read (the played card Mark picked reads at about 204 px wide on
   *  the MacBook's 1283 x 720 window: {@link CardSizes#LANDED_MIN_PX} tall). */
  public static final int READABLE_W = 200;
  /** The preference that holds the choice, and the one that marks the one-time move to Automatic. */
  public static final String PREF = "CARD_ZOOM_MODE", MOVED = "CARD_ZOOM_MODE_MOVED";

  private static volatile Mode mode = Mode.AUTO;
  public static Mode mode() { return mode; }
  public static void set(Mode m) { mode = m == null ? Mode.AUTO : m; }
  /** The mode named (AUTO, ALWAYS, NEVER), Automatic for anything else. */
  public static Mode parse(String s) {
    if (s != null) for (Mode m : Mode.values()) if (m.name().equalsIgnoreCase(s.trim())) return m;
    return Mode.AUTO;
  }
  /** Should hovering a card drawn {@code shownW} pixels wide enlarge it? Never when it is already the zoomed size. */
  public static boolean enlarge(int shownW) { return enlarge(mode, shownW); }
  public static boolean enlarge(Mode m, int shownW) {
    if (shownW >= CardSizes.ZOOM_W) return false;
    switch (m == null ? Mode.AUTO : m) {
      case NEVER: return false;
      case ALWAYS: return true;
      default: return shownW < READABLE_W;
    }
  }
  /**
   * Once per player: the choice becomes Automatic (the old tick, on or off, is not carried over), and a mark says it was
   * done. {@code get}/{@code put} read and write the module's preferences by name. Returns the mode in force.
   */
  public static Mode migrateOnce(Function<String, String> get, BiConsumer<String, String> put) {
    if (get.apply(MOVED) == null || get.apply(MOVED).isEmpty()) { put.accept(PREF, Mode.AUTO.name()); put.accept(MOVED, "1"); set(Mode.AUTO); return mode; }
    set(parse(get.apply(PREF))); return mode;
  }

  /** The setting's words in English (keys {@code ui.cardZoom.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.cardZoom.label", "Enlarge cards on hover");
    m.put("ui.cardZoom.AUTO", "Automatic");
    m.put("ui.cardZoom.ALWAYS", "Always");
    m.put("ui.cardZoom.NEVER", "Never");
    m.put("ui.cardZoom.tip", "Automatic enlarges a card only when it is too small to read on your screen.");
    EN = Collections.unmodifiableMap(m);
  }
}
