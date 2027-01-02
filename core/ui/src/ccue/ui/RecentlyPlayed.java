// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The scenario browser's "Recently played" grouping (Mark, 2 Jan 2027: "add recently played - last 20 unique scenarios
 * played", "can then filter further to find recent epic etc"): the last {@link #LIMIT} different scenarios the player has
 * started, here, online or against the bot, newest first, each once at its latest start. The browser's other filters
 * narrow those {@link #LIMIT} ({@link #shown}), so Epic with Recently played lists the Epic ones among them.
 *
 * <ul>
 * <li>The game calls {@link #played} when a game of a scenario starts (a new game, or a saved game or log opened to play
 *     on), and adds {@link ScenarioGroups#BY_RECENT} as the last choice of its "Group by" list.</li>
 * <li>{@link #seedFrom} fills the list from the games already in the player's game folder (their logs' names carry the
 *     scenario code, {@code ccue.vassal.LogNames}), so it is not empty on the first day.</li>
 * <li>With nothing played the choice is greyed, its tooltip {@code ui.recent.none}.</li>
 * <li>Each row may say when it was last played ({@link #when}).</li>
 * <li>{@link #check} is the test a game's harness runs on what its browser shows (register recent.check).</li>
 * </ul>
 * Kept in a small text file the game names (one line per scenario: code, tab, time in ms).
 */
public final class RecentlyPlayed {
  /** How many scenarios the list holds (Mark, 2 Jan 2027: 20). The one place to change it. */
  public static final int LIMIT = 20;

  /** The words the game supplies in its languages (core keys, English here). */
  public static final Map<String, String> EN = new LinkedHashMap<>();
  static {
    EN.put("ui.recent.group", "Recently played");
    EN.put("ui.recent.none", "No scenarios played yet");
    EN.put("ui.recent.today", "today");
    EN.put("ui.recent.yesterday", "yesterday");
    EN.put("ui.recent.daysAgo", "{0} days ago");
  }

  /** A scenario and when it was last started. */
  public static final class Entry {
    public final String code; public final long when;
    Entry(String code, long when) { this.code = code; this.when = when; }
    @Override public String toString() { return code + "@" + when; }
  }

  private final File store;
  private final LinkedHashMap<String, Long> last = new LinkedHashMap<>();

  /** @param store the file that keeps the list (the game's own, e.g. in its preferences folder); read now if it exists. */
  public RecentlyPlayed(File store) {
    this.store = store;
    if (store != null && store.isFile()) {
      try {
        for (String line : Files.readAllLines(store.toPath(), StandardCharsets.UTF_8)) {
          int t = line.indexOf('\t'); if (t <= 0) continue;
          try { put(line.substring(0, t), Long.parseLong(line.substring(t + 1).trim())); } catch (NumberFormatException ignored) {}
        }
      } catch (IOException ignored) {}
    }
  }
  /** Whether the store had nothing yet (the first run: {@link #seedFrom} then). */
  public boolean isNew() { return store == null || !store.isFile(); }

  private void put(String code, long when) {
    if (code == null || code.trim().isEmpty()) return;
    Long was = last.get(code);
    if (was == null || when > was) last.put(code, when);
  }

  /** A game of this scenario started now. */
  public synchronized void played(String code) { played(code, System.currentTimeMillis()); }
  /** A game of this scenario started at {@code when} (ms). Keeps the newest {@link #LIMIT} and saves. */
  public synchronized void played(String code, long when) { put(code, when); trimAndSave(); }

  /**
   * Fills the list from the games already in the player's game folder: every log (.vlog) named
   * {@code <prefix><code>-<players>-<key>} counts as a start of that scenario at the file's time. Only codes
   * {@code known} accepts count (a scenario the module no longer has is left out).
   */
  public synchronized void seedFrom(File gameFolder, String prefix, Predicate<String> known) {
    if (gameFolder == null || !gameFolder.isDirectory()) return;
    Deque<File[]> todo = new ArrayDeque<>(); todo.add(new File[] { gameFolder });
    Deque<Integer> depth = new ArrayDeque<>(); depth.add(0);
    while (!todo.isEmpty()) {
      File dir = todo.poll()[0]; int d = depth.poll();
      File[] fs = dir.listFiles(); if (fs == null) continue;
      for (File f : fs) {
        if (f.isDirectory()) { if (d < 3) { todo.add(new File[] { f }); depth.add(d + 1); } continue; }
        String code = codeOf(f.getName(), prefix);
        if (code != null && (known == null || known.test(code))) put(code, f.lastModified());
      }
    }
    trimAndSave();
  }
  /** The scenario code in a log's name ({@code CCNB001-MarkVsNick-03480c.vlog} → {@code B001}), or null. */
  public static String codeOf(String fileName, String prefix) {
    if (fileName == null || !fileName.endsWith(".vlog") || prefix == null || !fileName.startsWith(prefix)) return null;
    String rest = fileName.substring(prefix.length());
    int dash = rest.indexOf('-');
    if (dash <= 0 || rest.indexOf("Vs", dash) < 0) return null;
    return rest.substring(0, dash);
  }

  private void trimAndSave() {
    List<Entry> l = list();
    last.clear(); for (int i = l.size() - 1; i >= 0; i--) last.put(l.get(i).code, l.get(i).when);
    if (store == null) return;
    StringBuilder sb = new StringBuilder();
    for (Entry e : l) sb.append(e.code).append('\t').append(e.when).append('\n');
    try {
      File dir = store.getAbsoluteFile().getParentFile(); if (dir != null) dir.mkdirs();
      File tmp = new File(store.getPath() + ".tmp");
      Files.write(tmp.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
      Files.move(tmp.toPath(), store.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException ignored) {}
  }

  /** The list: at most {@link #LIMIT} different scenarios, newest first. */
  public synchronized List<Entry> list() {
    List<Entry> l = new ArrayList<>();
    for (Map.Entry<String, Long> e : last.entrySet()) l.add(new Entry(e.getKey(), e.getValue()));
    l.sort((a, b) -> Long.compare(b.when, a.when) != 0 ? Long.compare(b.when, a.when) : a.code.compareTo(b.code));
    return l.size() > LIMIT ? new ArrayList<>(l.subList(0, LIMIT)) : l;
  }
  /** Whether anything has been played (else the choice is greyed, tooltip {@code ui.recent.none}). */
  public boolean any() { return !list().isEmpty(); }
  /** When a scenario was last started (ms), or 0 when it is not in the list. */
  public synchronized long lastPlayed(String code) { for (Entry e : list()) if (e.code.equals(code)) return e.when; return 0; }

  /** What the browser lists under Recently played: the list's codes, newest first, that pass the browser's other filters. */
  public List<String> shown(Predicate<String> otherFilters) {
    List<String> out = new ArrayList<>();
    for (Entry e : list()) if (otherFilters == null || otherFilters.test(e.code)) out.add(e.code);
    return out;
  }

  /** When a scenario was last played, for its row: "today", "yesterday", "3 days ago" (up to 6), else the date. */
  public static String when(long when, long now, Locale locale, ZoneId zone, Function<String, String> words) {
    LocalDate d = Instant.ofEpochMilli(when).atZone(zone).toLocalDate(), n = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
    long days = ChronoUnit.DAYS.between(d, n);
    if (days <= 0) return word(words, "ui.recent.today");
    if (days == 1) return word(words, "ui.recent.yesterday");
    if (days < 7) return word(words, "ui.recent.daysAgo").replace("{0}", Long.toString(days));
    return d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale == null ? Locale.getDefault() : locale));
  }
  static String word(Function<String, String> words, String key) {
    String s = null;
    try { s = words == null ? null : words.apply(key); } catch (RuntimeException e) { s = null; }
    return s == null || s.isEmpty() || s.equals(key) ? EN.get(key) : s;
  }

  /**
   * The check a game's harness runs with its browser set to Recently played (register recent.check): what the browser
   * shows must be exactly {@link #shown} for the filters it has set, in that order, at most {@link #LIMIT}, each once.
   * @param shown         the scenario codes the browser lists, top to bottom
   * @param otherFilters  the browser's other filters as set (e.g. Epic only)
   * @return faults, empty when all pass
   */
  public static List<String> check(List<String> shown, RecentlyPlayed recent, Predicate<String> otherFilters) {
    List<String> out = new ArrayList<>();
    if (shown.size() > LIMIT) out.add("shows " + shown.size() + " scenarios, more than " + LIMIT);
    if (new HashSet<>(shown).size() != shown.size()) out.add("a scenario shown twice: " + shown);
    for (String c : shown) if (otherFilters != null && !otherFilters.test(c)) out.add(c + " shown though the other filters leave it out");
    List<String> want = recent.shown(otherFilters);
    if (!want.equals(shown)) out.add("shows " + shown + ", should show " + want + " (newest first)");
    return out;
  }
}
