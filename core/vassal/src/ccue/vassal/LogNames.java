package ccue.vassal;

import java.io.File;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Names of the automatic game logs (Mark, 16 Nov 2026): CCN&lt;scenario code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;game key&gt;, e.g.
 * CCNB001-MarkVsNick-03480c. The key (6 hex digits from the game's first action, the START with its seed) is the same on
 * every player's computer and in the game's test report, so one game's files have one name everywhere; it replaces the
 * date and number. A later session of the same game (a save or log opened to play on) goes in the same folder as
 * &lt;name&gt;-2, -3 and so on. Before then (11 Nov 2026): CCN&lt;scenario code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;yymmdd&gt;&lt;NN&gt;,
 * e.g. CCNMB02-MarkVsAI-26111103. NN counts the games whose names are the same in everything else: that scenario, those
 * players, that day (Mark, 12 Nov 2026, Q133; before, its number among all the scenario's logs). The name is both the game's folder and the base of its files (.vlog, .times,
 * .seats, .undo, chat.txt, battle.txt, report.md, .jpg, .vsav).
 *
 * Player 1 holds the scenario's first side (TOP), player 2 the second (BOTTOM): in a Match the names change places.
 * Logs made before then ("Game NNN/Game NNN.vlog", "Game NNN.vlog") keep their names and are read as before: every
 * reader takes a log's companions by its own base name.
 *
 * In core from v0.10.0 (from CCN UE; cc-ue-core docs/seeding.md, audit of 16 Nov 2026): no game types; the game
 * supplies its prefix (e.g. "CCN", "CCA") and the names.
 */
public final class LogNames {
  private LogNames() {}

  /** An old name: "Game 007" (folder) or "Game 007.vlog" (a loose log made before 9 Nov 2026). */
  static final Pattern OLD = Pattern.compile("Game (\\d+)(\\.vlog)?");
  /** A new name: "...-yymmddNN" (folder) or the same with .vlog. */
  static final Pattern NEW = Pattern.compile(".+-\\d{6}(\\d{2,})(\\.vlog)?");

  /** A name part: letters and digits only ("Mark B" → "MarkB"); "Open" when empty. */
  public static String part(String s) {
    String t = s == null ? "" : s.replaceAll("[^\\p{L}\\p{N}]", "");
    if (t.length() > 24) t = t.substring(0, 24);
    return t.isEmpty() ? "Open" : t;
  }
  /** The base name of a game's log. */
  public static String name(String prefix, String code, String player1, String player2, LocalDate day, int number) {
    return prefix + part(code) + "-" + part(player1) + "Vs" + part(player2) + "-"
        + String.format("%02d%02d%02d", day.getYear() % 100, day.getMonthValue(), day.getDayOfMonth()) + String.format("%02d", number);
  }
  /** The base name of a game's log by its key (from 16 Nov 2026): CCN&lt;code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;key&gt;. */
  public static String name(String prefix, String code, String player1, String player2, String key) {
    return prefix + part(code) + "-" + part(player1) + "Vs" + part(player2) + "-" + key;
  }
  /** The log file for a session of the game named name in its folder: name.vlog, or name-2.vlog, -3… when that game
   *  already has a log there (a later session). */
  public static File session(File gameDir, String name) {
    File f = new File(gameDir, name + ".vlog");
    for (int i = 2; f.exists() && i < 1000; i++) f = new File(gameDir, name + "-" + i + ".vlog");
    return f;
  }
  /** The name without its NN: CCN<code>-<player 1>Vs<player 2>-<yymmdd>. */
  public static String stem(String prefix, String code, String player1, String player2, LocalDate day) { String n = name(prefix, code, player1, player2, day, 0); return n.substring(0, n.length() - 2); }
  /** The next number for a name (Mark, 12 Nov 2026, Q133): one more than the highest NN among the logs in the folder whose
   *  name is the same in everything else (scenario, players, day). */
  public static int nextFor(File dir, String stem) {
    Pattern p = Pattern.compile(Pattern.quote(stem) + "(\\d{2,})(\\.vlog)?");
    int n = 0;
    File[] in = dir == null ? null : dir.listFiles();
    if (in != null) for (File x : in) { Matcher m = p.matcher(x.getName()); if (m.matches()) try { n = Math.max(n, Integer.parseInt(m.group(1))); } catch (NumberFormatException e) { } }
    return n + 1;
  }
  /** The game number a file or folder in a scenario's log folder holds, or 0 when it is no game log. */
  public static int number(String fileName, boolean isDirectory) {
    Matcher o = OLD.matcher(fileName);
    if (o.matches() && (isDirectory == (o.group(2) == null))) return Integer.parseInt(o.group(1));
    Matcher n = NEW.matcher(fileName);
    if (n.matches() && (isDirectory == (n.group(2) == null))) { try { return Integer.parseInt(n.group(1)); } catch (NumberFormatException e) { return 0; } }
    return 0;
  }
  /** The next game number in a scenario's log folder (old and new names counted alike). */
  public static int next(File dir) {
    int n = 0;
    File[] in = dir.listFiles();
    if (in != null) for (File x : in) n = Math.max(n, number(x.getName(), x.isDirectory()));
    return n + 1;
  }
  /** A companion file of a log: "&lt;base&gt;&lt;suffix&gt;" beside it (suffix e.g. " chat.txt", ".jpg"). */
  public static File beside(File vlog, String suffix) {
    String n = vlog.getName();
    return new File(vlog.getParentFile(), (n.endsWith(".vlog") ? n.substring(0, n.length() - 5) : n) + suffix);
  }
}
