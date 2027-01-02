package ccue.vassal;

import java.util.function.Function;
import java.util.function.Supplier;
import VASSAL.build.GameModule;
import ccue.ui.WindowNames;

/**
 * Window names for a module on Vassal (core {@link WindowNames}, Mark 2 Jan 2027): every window of the module ends with
 * the game's short id ("Chat · CCM WOTR01 b0fa9e"), and the main window, while a battle is open, reads "First Battle of
 * St Albans · CCM WOTR01 b0fa9e", with " · not logging" after it when Vassal is not logging the game (the one thing
 * Vassal's own title told the player). With no battle open the main window keeps Vassal's title. Call once, when the
 * module starts; call {@link WindowNames#refresh()} when a battle opens or closes.
 *
 * @param shortName   the game's short name ("CCM")
 * @param moduleTitle the module's full title, dropped from the front of window titles ("Commands & Colors: Medieval UE")
 * @param battleId    while a battle is open: its code and id ("WOTR01 b0fa9e"); else null
 * @param battleName  while a battle is open: its name ("First Battle of St Albans"); else null
 * @param words       the game's words: key ui.window.notLogging ("not logging"), ui.window.replaying ("replaying")
 */
public final class MainTitle {
  private MainTitle() {}

  public static void install(GameModule gm, String shortName, String moduleTitle, Supplier<String> battleId,
                             Supplier<String> battleName, Function<String, String> words) {
    WindowNames.setGame(shortName, moduleTitle, battleId);
    WindowNames.setMainNote(() -> note(gm == null ? null : gm.getGameFileMode(), words));
    WindowNames.install();
    if (gm != null && gm.getPlayerWindow() != null) WindowNames.tagMain(gm.getPlayerWindow(), battleName);
  }

  /** The words after the main window's name: none while logging, "replaying" in a replay, else "not logging". */
  static String note(GameModule.GameFileMode m, Function<String, String> words) {
    if (m == GameModule.GameFileMode.LOGGING_GAME) return null;
    if (m == GameModule.GameFileMode.REPLAYING_GAME) return word(words, "ui.window.replaying", "replaying");
    return word(words, "ui.window.notLogging", "not logging");
  }

  private static String word(Function<String, String> words, String key, String en) {
    String s = null;
    try { s = words == null ? null : words.apply(key); } catch (RuntimeException e) { s = null; }
    return s == null || s.isEmpty() || s.equals(key) ? en : s;
  }
}
