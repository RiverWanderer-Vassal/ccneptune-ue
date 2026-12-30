package ccue.results;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a game ended, for a game in play, a save or a log being replayed (core standard "Every action's time in the
 * game's files"; Mark, 30 Dec 2026, on logging a replayed game's result: "for replays do we know the date the game
 * ends ?" and "it needs to be core"). The answer, best first:
 * <ol>
 *   <li>{@link Source#ACTIONS}: the time of the game's last timed action, from the times record the game carries in its
 *       own files ({@link GameTimes}, {@link LogTimes}; CCN from 0.1.155, every UE game by the standard);</li>
 *   <li>{@link Source#SAVED}: for a file with no times (made by an older module), when Vassal saved it (savedata's
 *       dateSaved): the end of a log written as the game was played, or a little after;</li>
 *   <li>{@link Source#NONE}: nothing known (the caller may use the file's own date, or ask).</li>
 * </ol>
 * Game-free: a game names its own times tag (CCN "CCN6T", CCA "CCAUEI", CCSB "CCSB6T", CCM "CCMUEI", Neptune
 * "CCNEPUEI"); a null tag reads any record in the times format. {@link When#upTo} says which action the time belongs
 * to, so a game can tell whether the record reaches its last action (a log made partly by an older module may stop short).
 */
public final class GameEnd {
  private GameEnd() {}

  public enum Source { ACTIONS, SAVED, NONE }

  /** The answer: the time (ms since 1970, 0 with none), where it came from, and the action it is the time of (-1 unless
   *  from the actions). */
  public static final class When {
    public final long at; public final Source source; public final int upTo;
    When(long at, Source source, int upTo) { this.at = at; this.source = source; this.upTo = upTo; }
    public boolean known() { return source != Source.NONE; }
    /** The day it ended, in this computer's time zone (null with none): for a results form's Date Played. */
    public java.time.LocalDate date() { return known() ? java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() : null; }
    @Override public String toString() { return source + (known() ? " " + java.time.Instant.ofEpochMilli(at) : "") + (upTo >= 0 ? " (action " + upTo + ")" : ""); }
  }

  /** Any record in the times format: tag, key, entries with at least one "index:ms". */
  private static final Pattern ANY = Pattern.compile("[A-Z][A-Z0-9]{2,9}\t([0-9a-f]{12})\t((?:R?[0-9]+(?::[0-9]+)?,)*[0-9]+:[0-9]{9,}(?:,R?[0-9]+(?::[0-9]+)?)*)");

  /** For a decoded game text (a save's or log's): its times record under this tag (null: any), else dateSaved. Where the
   *  text holds records of more than one game, the one with the most entries is taken (a log holds one game; the rest
   *  are strays). */
  public static When of(String gameText, String tag, long dateSaved) {
    String payload = payload(gameText, tag);
    TreeMap<Integer, Long> t = new TreeMap<>();
    LogTimes.parse(payload, t, new TreeSet<>());
    if (!t.isEmpty()) {
      long latest = 0; for (long v : t.values()) latest = Math.max(latest, v);   // the last action's time (an undone and remade step keeps its first time, so take the latest seen)
      return new When(latest, Source.ACTIONS, t.lastKey());
    }
    return dateSaved > 0 ? new When(dateSaved, Source.SAVED, -1) : new When(0, Source.NONE, -1);
  }

  /** For a .vlog or .vsav file's bytes. */
  public static When of(byte[] file, String tag) throws IOException {
    String text = ccue.vlog.SavedGame.text(file);
    return of(text, tag, dateSaved(file));
  }
  public static When of(java.nio.file.Path file, String tag) throws IOException { return of(java.nio.file.Files.readAllBytes(file), tag); }

  /** The game in play, from this computer's record ({@link GameTimes}: a log stepped through brings its record in with
   *  its starting state); dateSaved for the file it came from, 0 with none. */
  public static When live(long dateSaved) {
    String all = GameTimes.all();
    return of(all.isEmpty() ? "" : "LIVE\t" + (GameTimes.key().isEmpty() ? "000000000000" : GameTimes.key()) + "\t" + all, "LIVE", dateSaved);
  }

  /** savedata's dateSaved, or 0. */
  public static long dateSaved(byte[] file) {
    try {
      byte[] d = ccue.vlog.SavedGame.entry(file, "savedata");
      if (d == null) return 0;
      Matcher m = Pattern.compile("<dateSaved>(\\d+)</dateSaved>").matcher(new String(d, StandardCharsets.UTF_8));
      return m.find() ? Long.parseLong(m.group(1)) : 0;
    } catch (IOException | NumberFormatException e) { return 0; }
  }

  private static String payload(String text, String tag) {
    if (text == null || text.isEmpty()) return "";
    Map<String, StringBuilder> byKey = new TreeMap<>();
    Matcher m = tag == null ? ANY.matcher(text) : Pattern.compile(Pattern.quote(tag) + "\t([0-9a-f]{12})\t([0-9:,R]*)").matcher(text);
    while (m.find()) if (!m.group(2).isEmpty()) byKey.computeIfAbsent(m.group(1), k -> new StringBuilder()).append(',').append(m.group(2));
    String best = ""; int most = -1;
    for (StringBuilder b : byKey.values()) { int n = b.toString().split(",").length; if (n > most) { most = n; best = b.substring(1); } }
    return best;
  }
}
