package ccue.results;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A scenario's results as its public page on commandsandcolors.net shows them, read without signing in (core, Mark
 * 30 Dec 2026, the game-over window's "Log result" button: "if you can determine that the game has been logged
 * previously, grey the button"). From the page: Total Plays, the Top Army's and Bottom Army's win shares, and the
 * Scenario Stats list, one row per logged game: "Top player (VP) vs Bottom player (VP)" and the date played.
 *
 * Top Army is the army set up along the top edge of the map, listed first in the scenario's Battle Notes: side 0 in every
 * UE game. Only reading; nothing is ever sent to the site.
 */
public final class SiteResults {
  /** One logged game: the Top Army's player and VP (Victory Banners), the Bottom Army's, the date played (null if unread). */
  public static final class Row {
    public final String top, bottom; public final int topVp, bottomVp; public final LocalDate date;
    public Row(String top, int topVp, String bottom, int bottomVp, LocalDate date) { this.top = top; this.topVp = topVp; this.bottom = bottom; this.bottomVp = bottomVp; this.date = date; }
    @Override public String toString() { return top + " (" + topVp + ") vs " + bottom + " (" + bottomVp + ") " + date; }
  }

  /** Games logged (-1 unread), the Top Army's and Bottom Army's win shares in % (-1 unread), and the listed games. */
  public final int plays, topPct, bottomPct;
  public final List<Row> rows;

  SiteResults(int plays, int topPct, int bottomPct, List<Row> rows) { this.plays = plays; this.topPct = topPct; this.bottomPct = bottomPct; this.rows = Collections.unmodifiableList(rows); }

  private static final Pattern PLAYS = Pattern.compile("Total\\s+Plays:\\s*</span>\\s*<span[^>]*>\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern SHARE = Pattern.compile("(Top|Bottom)\\s+Army\\s*</div>.*?\\((\\d+)%\\)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern TABLE = Pattern.compile("Matchup\\s*\\(Top Army vs Bottom Army\\)(.*?)</table>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern ROW = Pattern.compile("<tr>(.*?)</tr>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern CELL = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern MATCH = Pattern.compile("^(.*?)\\s*\\((\\d+)\\)\\s*vs\\s*(.*?)\\s*\\((\\d+)\\)\\s*$", Pattern.DOTALL);

  /** Reads a scenario page's HTML; null when it isn't one (no Total Plays). */
  public static SiteResults parse(String html) {
    if (html == null) return null;
    Matcher m = PLAYS.matcher(html);
    if (!m.find()) return null;
    int plays = Integer.parseInt(m.group(1));
    int top = -1, bottom = -1;
    Matcher s = SHARE.matcher(html.substring(m.end(), Math.min(html.length(), m.end() + 6000)));
    while (s.find()) { int v = Integer.parseInt(s.group(2)); if (s.group(1).equalsIgnoreCase("Top")) { if (top < 0) top = v; } else if (bottom < 0) bottom = v; }
    List<Row> rows = new ArrayList<>();
    Matcher t = TABLE.matcher(html);
    if (t.find()) {
      Matcher r = ROW.matcher(t.group(1));
      while (r.find()) {
        List<String> cells = new ArrayList<>();
        Matcher c = CELL.matcher(r.group(1));
        while (c.find()) cells.add(text(c.group(1)));
        if (cells.isEmpty()) continue;
        Matcher x = MATCH.matcher(cells.get(0));
        if (!x.find()) continue;
        LocalDate d = null;
        if (cells.size() > 1) try { d = LocalDate.parse(cells.get(1).trim()); } catch (RuntimeException ignored) { }
        rows.add(new Row(x.group(1).trim(), Integer.parseInt(x.group(2)), x.group(3).trim(), Integer.parseInt(x.group(4)), d));
      }
    }
    return new SiteResults(plays, top, bottom, rows);
  }

  /** A cell's text: tags out, entities read, spaces folded. */
  static String text(String h) {
    String s = h.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'");
    return s.replaceAll("\\s+", " ").trim();
  }

  /**
   * Is this game already in the list? A row with the same VP for each army, played on the game's last day or the day
   * after (a game finished near midnight, a different time zone), and, where any names are given, one of them as either
   * player (case and spaces ignored: commandsandcolors.net names, Discord or Vassal names the module knows).
   */
  public Row logged(int topVp, int bottomVp, LocalDate ended, Collection<String> names) {
    Set<String> known = new HashSet<>();
    if (names != null) for (String n : names) if (n != null && !n.trim().isEmpty()) known.add(fold(n));
    for (Row r : rows) {
      if (r.topVp != topVp || r.bottomVp != bottomVp) continue;
      if (ended != null && r.date != null && (r.date.isBefore(ended.minusDays(1)) || r.date.isAfter(ended.plusDays(1)))) continue;
      if (!known.isEmpty() && !known.contains(fold(r.top)) && !known.contains(fold(r.bottom))) continue;
      return r;
    }
    return null;
  }
  static String fold(String s) { return s.replaceAll("\\s+", "").toLowerCase(Locale.ROOT); }

  /** Reads the page at {@code url} (off the event thread): null when the site can't be reached or the page isn't a scenario's. */
  public static SiteResults fetch(String url, int timeoutMs) {
    try {
      HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
      c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs);
      c.setInstanceFollowRedirects(true);
      c.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; C&C Ultimate Edition for Vassal)");
      c.setRequestProperty("Accept", "text/html");
      if (c.getResponseCode() != 200) return null;
      try (InputStream in = c.getInputStream()) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0 && b.size() < 4_000_000) b.write(buf, 0, n);
        return parse(new String(b.toByteArray(), StandardCharsets.UTF_8));
      }
    } catch (Exception e) { return null; }
  }
}
