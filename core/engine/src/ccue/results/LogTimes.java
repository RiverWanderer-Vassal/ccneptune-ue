package ccue.results;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The times a game carries in its own files (from CCN UE 0.1.155, `CCN6T`; Mark, 16 Nov 2026: one file per game, for
 * posting on commandsandcolors.net, the statistics coming from replaying the log). Each record is
 * "&lt;tag&gt; \t key \t entries": the key the first 12 hex digits of SHA-256 of the game's first action, the entries "i:ms" and
 * "Ri" (a session break before action i), comma-separated. Each game names its own tag (CCN keeps "CCN6T"); older
 * modules skip it. The live record is {@link GameTimes}.
 */
public final class LogTimes {
  private LogTimes() {}

  /** Every payload with this tag in a decoded game text, for the game with this key (null: any key). */
  public static String collect(String gameText, String tag, String key) {
    StringBuilder b = new StringBuilder();
    if (gameText == null || tag == null || tag.isEmpty()) return "";
    Matcher m = Pattern.compile(Pattern.quote(tag) + "\t([0-9a-f]{12})\t([0-9:,R]*)").matcher(gameText);
    while (m.find()) if ((key == null || m.group(1).equals(key)) && !m.group(2).isEmpty()) { if (b.length() > 0) b.append(','); b.append(m.group(2)); }
    return b.toString();
  }

  /** The game's key from its first action ("" with none). */
  public static String key(String firstAction) {
    if (firstAction == null || firstAction.isEmpty()) return "";
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(firstAction.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder h = new StringBuilder(); for (int i = 0; i < 6; i++) h.append(String.format("%02x", d[i]));
      return h.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }

  /** Entries as {@link Timeline} reads them (docs/results-format.md): "index \t ms" lines, RESUME before a break; each
   *  action keeps its earliest time. */
  public static String timelineText(String payload) {
    TreeMap<Integer, Long> t = new TreeMap<>(); TreeSet<Integer> r = new TreeSet<>();
    parse(payload, t, r);
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, Long> e : t.entrySet()) { if (r.contains(e.getKey())) b.append("RESUME\n"); b.append(e.getKey()).append('\t').append(e.getValue()).append('\n'); }
    return b.toString();
  }

  /** Reads a payload into times (earliest kept) and breaks. */
  static void parse(String payload, TreeMap<Integer, Long> times, TreeSet<Integer> breaks) {
    if (payload == null) return;
    for (String e : payload.split(",")) {
      try {
        if (e.startsWith("R")) breaks.add(Integer.parseInt(e.substring(1)));
        else { int c = e.indexOf(':'); if (c > 0) times.merge(Integer.parseInt(e.substring(0, c)), Long.parseLong(e.substring(c + 1)), Math::min); }
      } catch (NumberFormatException ignored) { }
    }
  }
}
