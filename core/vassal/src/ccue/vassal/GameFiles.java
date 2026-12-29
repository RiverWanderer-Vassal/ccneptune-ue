package ccue.vassal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * The diagnostic files beside a game's log (core standard; from CCN, 29 Dec 2026): what Mark's rule "tester reports:
 * use the diagnostics first" depends on. All three are named after the log ({@link LogNames#beside}), so the test
 * report's game files carry them.
 * <ul>
 * <li><b>"&lt;log&gt; battle.txt"</b>: the battle log in English, each line with the index of the action that wrote it.
 *     The game makes the text; {@link #battleLog} writes it when the game ends and when it is closed.</li>
 * <li><b>"&lt;log&gt;.why"</b>: the computer opponent's reasons, one line per computer action,
 *     {@code <action index>\t<side>\t<encoded action>\t<reason>}; a line whose action was later undone stays, marked
 *     {@code \tUNDONE} (the choice taken back is often the one commented on). {@link #why}.</li>
 * <li><b>"&lt;log&gt;.undo"</b>: every undo, with the time, the step it went back to, who, and the actions taken back
 *     (they are out of the Vassal log, so the log replays the game as finally played). {@link #undone}.</li>
 * </ul>
 * The game sets {@link #log} to its log being written (null when none), calls {@link #newGame} when a new log begins,
 * and the three methods as things happen. Nothing is written while there is no log.
 */
public final class GameFiles {
  private GameFiles() {}

  /** The game's log being written now, or null. */
  public static volatile Supplier<File> log = () -> null;

  /** A new game (a new log): the reasons and undos noted are this game's. */
  public static synchronized void newGame() { whyLines.clear(); whyKey = null; undos.clear(); }

  // ---------------------------------------------------------------- battle.txt

  /** Write the battle log beside the log ({@code text}: the game's English battle log, lines with their action index). */
  public static void battleLog(File log, String text) {
    if (log == null || text == null) return;
    try { Files.write(LogNames.beside(log, " battle.txt").toPath(), text.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
  }

  // ---------------------------------------------------------------- .why

  /** {index, side, action, reason, undone} for this game, in order. */
  private static final List<String[]> whyLines = new ArrayList<>();
  private static String whyKey;

  /**
   * A computer choice, made at history index {@code index} (the action's own index once applied). {@code gameKey}
   * names the game (a new key starts the list again); {@code action} is the game's encoding of the action.
   */
  public static synchronized void why(String gameKey, int index, String side, String action, String reason) {
    if (gameKey != null && !gameKey.equals(whyKey)) { whyLines.clear(); whyKey = gameKey; }
    markUndone(index);
    whyLines.add(new String[] { String.valueOf(index), clean(side), clean(action), clean(reason), "" });
    writeWhy();
  }
  private static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' '); }
  private static void markUndone(int fromIndex) {
    for (String[] l : whyLines) if (Integer.parseInt(l[0]) >= fromIndex && l[4].isEmpty()) l[4] = "UNDONE";
  }
  /** The reasons of the last {@code n} actions still in the game (for a report's debug details). */
  public static synchronized List<String> lastWhy(String gameKey, int historySize, int n) {
    List<String> out = new ArrayList<>();
    if (gameKey == null || !gameKey.equals(whyKey)) return out;
    for (String[] l : whyLines) {
      int i = Integer.parseInt(l[0]);
      if (i >= historySize - n && i < historySize && l[4].isEmpty()) out.add("  #" + l[0] + " " + l[1] + " " + l[2].replaceAll("\\|~.*", "") + " \u2014 " + l[3]);
    }
    return out;
  }
  /** The .why file's text as it stands. */
  public static synchronized String whyText() {
    StringBuilder sb = new StringBuilder();
    for (String[] l : whyLines) sb.append(l[0]).append('\t').append(l[1]).append('\t').append(l[2]).append('\t').append(l[3]).append(l[4].isEmpty() ? "" : "\t" + l[4]).append('\n');
    return sb.toString();
  }
  private static void writeWhy() {
    File f = current(); if (f == null) return;
    try { Files.write(LogNames.beside(f, ".why").toPath(), whyText().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
  }

  // ---------------------------------------------------------------- .undo

  private static final List<String> undos = new ArrayList<>();

  /**
   * The steps from step {@code at} on were undone ({@code actions}: each in the game's encoding; {@code by}: who, or
   * null). Noted in the .undo file and for the report, and the computer's reasons for those steps marked undone. The
   * game still takes them out of its Vassal log itself. Returns the entry written.
   */
  public static synchronized String undone(int at, List<String> actions, String by) {
    String when = java.time.LocalDateTime.now().withNano(0).toString();
    StringBuilder sb = new StringBuilder(when).append("\tundo from step ").append(at).append(" (").append(actions.size()).append(" step").append(actions.size() == 1 ? "" : "s").append(")")
        .append(by == null || by.isEmpty() ? "" : " by " + by).append('\n');
    for (String a : actions) sb.append('\t').append(a).append('\n');
    undos.add(sb.toString());
    markUndone(at); writeWhy();
    File f = current();
    if (f != null) {
      try { Files.write(LogNames.beside(f, ".undo").toPath(), sb.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (Exception ignored) { }
    }
    return sb.toString();
  }
  /** Every undo noted for this game, in order (the report's summary counts them). */
  public static synchronized List<String> undos() { return Collections.unmodifiableList(new ArrayList<>(undos)); }

  private static File current() { try { return log.get(); } catch (RuntimeException e) { return null; } }
}
