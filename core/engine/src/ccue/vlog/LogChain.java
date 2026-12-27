package ccue.vlog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Joins a chain of logs of one game into one log that can be stepped through from start to finish (Mark, 26 Nov 2026:
 * "that report thing needs to be able to chain multiple game logs together or print one individual file"; core
 * standard "Report a game"). The method is the vlog_join script's (project file knowledge/claude/vassal-log-join.md),
 * kept step for step so the two give the same file:
 * <ul>
 *   <li>the first log is kept whole, with its starting position;</li>
 *   <li>every later log adds its moves (its "LOG" entries); its own starting position is dropped, since the moves before
 *       it lead there;</li>
 *   <li>a log started before the one before it was stepped to its end carries those unplayed steps again: the longest run
 *       of moves that both ends the previous log and starts this one is kept once;</li>
 *   <li>warnings, in plain words, for a log with no moves, a log starting from the same position as the first (sent
 *       twice, or not stepped through), and a log from another module or version.</li>
 * </ul>
 * It cannot mend a missing log or logs given out of order: the replay runs, with pieces out of place from that point.
 * {@link #order} puts logs in play order by the numbers in their names, else by when they were saved.
 */
public final class LogChain {
  static final char ESC = SavedGame.ESC;

  /** One log as read. */
  public static final class Log {
    public final String name; final String text; final byte[] savedGame; final Map<String, byte[]> extra; final String key;
    Log(String name, String text, String key, Map<String, byte[]> extra) { this.name = name; this.text = text; this.key = key; this.extra = extra; this.savedGame = null; }
    /** When VASSAL saved it (savedata's dateSaved), or 0. */
    public long saved() {
      byte[] d = extra.get("savedata"); if (d == null) return 0;
      String s = new String(d, StandardCharsets.UTF_8).replaceAll("(?s).*<dateSaved>(\\d+)</dateSaved>.*", "$1");
      try { return Long.parseLong(s); } catch (NumberFormatException e) { return 0; }
    }
    /** Its moves (LOG entries). */
    public int moves() { int n = 0; for (String e : entries(text)) if (e.startsWith("LOG\t")) n++; return n; }
  }

  /** What joining gave: the joined file's bytes, a line per log, and the warnings. */
  public static final class Result {
    public byte[] file; public int moves;
    public final List<String> lines = new ArrayList<>(), warnings = new ArrayList<>();
    /** Per log, in order: the moves it added and the repeated moves dropped (for the report dialog's list). */
    public final List<int[]> perLog = new ArrayList<>();
  }

  /** Reads a .vlog (or .vsav). */
  public static Log read(Path p) throws IOException { return read(p.getFileName().toString(), Files.readAllBytes(p)); }
  public static Log read(String name, byte[] zip) throws IOException {
    Map<String, byte[]> extra = new LinkedHashMap<>(); byte[] sg = null;
    try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
        byte[] b = z.readAllBytes();
        if (e.getName().equals("savedGame")) sg = b; else extra.put(e.getName(), b);
      }
    }
    if (sg == null) throw new IOException(name + ": not a Vassal save or log (no savedGame)");
    String raw = new String(ccue.results.GameLog.unXz(sg), StandardCharsets.ISO_8859_1);
    String key = raw.startsWith("!VCSK") ? raw.substring(5, 7) : null;
    return new Log(name, SavedGame.text(zip), key, extra);
  }

  /** Play order: by the numbers in the names when every name has one (01_turn1, 02_turn2, … ; 2 before 10), else by when
   *  each was saved, then by name. */
  public static List<Log> order(List<Log> logs) {
    List<Log> l = new ArrayList<>(logs);
    boolean numbered = l.stream().allMatch(x -> x.name.matches(".*\\d.*"));
    Comparator<Log> byName = (a, b) -> natural(a.name, b.name);
    l.sort(numbered ? byName : Comparator.comparingLong(Log::saved).thenComparing(byName));
    return l;
  }
  /** Compares names with their numbers taken as numbers ("turn2" before "turn10"). */
  public static int natural(String a, String b) {
    String[] x = a.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)"), y = b.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
    for (int i = 0; i < Math.min(x.length, y.length); i++) {
      int c;
      if (x[i].matches("\\d+") && y[i].matches("\\d+")) c = new java.math.BigInteger(x[i]).compareTo(new java.math.BigInteger(y[i]));
      else c = x[i].compareToIgnoreCase(y[i]);
      if (c != 0) return c;
    }
    return Integer.compare(x.length, y.length);
  }

  /** Joins logs given in play order. */
  public static Result join(List<Log> logs) throws IOException {
    if (logs.size() < 2) throw new IllegalArgumentException("Joining needs at least two logs.");
    Result r = new Result();
    Log first = logs.get(0);
    byte[] md0 = first.extra.get("moduledata");
    for (Log lg : logs.subList(1, logs.size()))
      if (!Arrays.equals(lg.extra.get("moduledata"), md0)) r.warnings.add(lg.name + " was made with another module or version than " + first.name + ".");
    StringBuilder joined = new StringBuilder(first.text);
    int total = 0; for (String e : entries(first.text)) if (e.startsWith("LOG\t")) total++;
    String tail0 = movesTail(first.text), start0 = first.text.substring(0, first.text.length() - tail0.length());
    List<String> prev = new ArrayList<>(); for (String e : entries(first.text)) if (e.startsWith("LOG\t")) prev.add(e);
    r.lines.add(first.name + ": " + total + " moves, with its starting position");
    r.perLog.add(new int[] { total, 0 });
    for (Log lg : logs.subList(1, logs.size())) {
      String tail = movesTail(lg.text);
      List<String> moves = new ArrayList<>();
      if (!tail.isEmpty()) for (String e : entries(tail.substring(1))) if (e.startsWith("LOG\t")) moves.add(e);
      if (moves.isEmpty()) { r.warnings.add(lg.name + " has no moves, so it was left out."); r.perLog.add(new int[] { 0, 0 }); continue; }
      String start = lg.text.substring(0, lg.text.length() - tail.length());
      if (start.equals(start0)) r.warnings.add(lg.name + " starts from the same position as the first log. Was it sent twice, or started without stepping through the one before?");
      int overlap = 0;
      for (int n = Math.min(prev.size(), moves.size()); n > 0; n--)
        if (prev.subList(prev.size() - n, prev.size()).equals(moves.subList(0, n))) { overlap = n; break; }
      if (overlap > 0) {
        moves = new ArrayList<>(moves.subList(overlap, moves.size()));
        r.lines.add(lg.name + ": its first " + overlap + " moves repeat the end of the log before it, kept once");
        if (moves.isEmpty()) { r.warnings.add(lg.name + " has nothing new after the repeated moves, so it was left out."); r.perLog.add(new int[] { 0, overlap }); continue; }
        tail = ESC + String.join(String.valueOf(ESC), moves);
      }
      joined.append(tail); total += moves.size(); prev = moves;
      r.lines.add(lg.name + ": " + moves.size() + " moves added");
      r.perLog.add(new int[] { moves.size(), overlap });
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(out)) {
      z.putNextEntry(new ZipEntry("savedGame")); z.write(encode(joined.toString(), first.key)); z.closeEntry();
      for (Map.Entry<String, byte[]> e : first.extra.entrySet()) { z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); z.closeEntry(); }
    }
    r.file = out.toByteArray(); r.moves = total;
    r.lines.add("Joined: " + total + " moves from " + logs.size() + " logs");
    return r;
  }

  static byte[] encode(String text, String key) {
    if (key == null) return text.getBytes(StandardCharsets.UTF_8);
    int k = Integer.parseInt(key, 16);
    byte[] b = text.getBytes(StandardCharsets.UTF_8);
    StringBuilder h = new StringBuilder("!VCSK").append(key);
    for (byte x : b) { int v = (x ^ k) & 0xff; h.append(Character.forDigit(v >> 4, 16)).append(Character.forDigit(v & 15, 16)); }
    return h.toString().getBytes(StandardCharsets.US_ASCII);
  }

  /** Top-level ESC separators: an ESC not escaped by an odd run of backslashes. */
  static List<Integer> splits(String text) {
    List<Integer> out = new ArrayList<>();
    for (int i = 0; i < text.length(); i++) if (text.charAt(i) == ESC) {
      int n = 0; for (int j = i - 1; j >= 0 && text.charAt(j) == '\\'; j--) n++;
      if (n % 2 == 0) out.add(i);
    }
    return out;
  }
  static List<String> entries(String text) {
    List<Integer> c = new ArrayList<>(); c.add(-1); c.addAll(splits(text)); c.add(text.length());
    List<String> out = new ArrayList<>();
    for (int i = 0; i + 1 < c.size(); i++) out.add(text.substring(c.get(i) + 1, c.get(i + 1)));
    return out;
  }
  /** Everything from the first top-level LOG entry on, starting with its ESC; "" when there is none. */
  static String movesTail(String text) {
    for (int i : splits(text)) if (text.startsWith("LOG\t", i + 1)) return text.substring(i);
    return "";
  }

  /** Command line: java ccue.vlog.LogChain OUT.vlog LOG1.vlog LOG2.vlog … (in play order; "--order" sorts them first). */
  public static void main(String[] a) throws IOException {
    boolean sort = a.length > 0 && a[0].equals("--order"); int s = sort ? 1 : 0;
    if (a.length - s < 3) { System.out.println("Usage: LogChain [--order] OUT.vlog LOG1.vlog LOG2.vlog ..."); System.exit(2); }
    List<Log> logs = new ArrayList<>(); for (int i = s + 1; i < a.length; i++) logs.add(read(Paths.get(a[i])));
    if (sort) logs = order(logs);
    Result r = join(logs);
    Files.write(Paths.get(a[s]), r.file);
    r.lines.forEach(System.out::println); r.warnings.forEach(w -> System.out.println("WARNING: " + w));
  }
  private LogChain() {}
}
