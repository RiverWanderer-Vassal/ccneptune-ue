// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/**
 * Record video (Mark, 11 Nov 2026): the player who wants a film switches recording on and off as the game goes; the
 * film follows the game's own steps, so time spent thinking or away is never in it, and an undone step drops out.
 * Nothing is filmed while playing: the recorder only notes which stretches of the game (by action number) are wanted,
 * and GameFilm makes the video from the game record afterwards. The note is kept per game in the player's logs folder
 * ("<scenario>/Recordings/<game key>.film"), so recording carries on across saves and reloads. Local to the player who
 * records: nothing is sent to the others and the game record is unchanged.
 * Game-neutral (possibly core, with GameFilm).
 */
public final class FilmRecorder {
  final File file;
  private final List<int[]> marks = new ArrayList<>();   // {kind (1 start, 0 stop), action number}

  public FilmRecorder(File file) {
    this.file = file;
    try {
      if (file.exists()) for (String l : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
        String[] p = l.trim().split("\\s+");
        if (p.length == 2 && (p[0].equals("start") || p[0].equals("stop"))) marks.add(new int[] { p[0].equals("start") ? 1 : 0, Integer.parseInt(p[1]) });
      }
    } catch (IOException | NumberFormatException e) { /* a fresh record */ }
  }

  /** The note file for a game: its scenario folder, keyed by the scenario and the game's first step (the start, with
   *  its options and the opening deal's seed: the same for the whole game, across saves and reloads). Null before the
   *  game has started. */
  public static File fileFor(File scenarioFolder, String scenario, List<String> history) {
    if (history.isEmpty()) return null;
    StringBuilder sb = new StringBuilder(scenario).append('|').append(history.get(0));
    String key;
    try {
      byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(); for (int i = 0; i < 6; i++) hex.append(String.format("%02x", d[i])); key = hex.toString();
    } catch (Exception e) { key = Integer.toHexString(sb.toString().hashCode()); }
    return new File(new File(scenarioFolder, "Recordings"), key + ".film");
  }

  public boolean fileEquals(File f) { return f != null && f.getAbsoluteFile().equals(file.getAbsoluteFile()); }
  public boolean recording() { return !marks.isEmpty() && marks.get(marks.size() - 1)[0] == 1; }
  public boolean hasFilm(int historySize) { return !segments(historySize).isEmpty(); }

  public void start(int at) { if (!recording()) { marks.add(new int[] { 1, at }); save(); } }
  public void stop(int at) { if (recording()) { marks.add(new int[] { 0, at }); save(); } }

  /** The recorded stretches, cut to the game as it now stands (undone steps drop out); an open one runs to the end. */
  public List<int[]> segments(int historySize) {
    List<int[]> l = new ArrayList<>(); Integer from = null;
    for (int[] m : marks) {
      if (m[0] == 1) { if (from == null) from = m[1]; }
      else if (from != null) { add(l, from, m[1], historySize); from = null; }
    }
    if (from != null) add(l, from, historySize, historySize);
    return l;
  }
  private static void add(List<int[]> l, int from, int to, int size) {
    from = Math.min(from, size); to = Math.min(to, size);
    if (to <= from) return;
    if (!l.isEmpty() && l.get(l.size() - 1)[1] >= from) { l.get(l.size() - 1)[1] = Math.max(l.get(l.size() - 1)[1], to); return; }
    l.add(new int[] { from, to });
  }
  /** GameFilm's -Dsegments value. */
  public String spec(int historySize) {
    StringBuilder sb = new StringBuilder();
    for (int[] s : segments(historySize)) sb.append(sb.length() > 0 ? "," : "").append(s[0]).append('-').append(s[1]);
    return sb.toString();
  }
  /** Steps recorded so far. */
  public int steps(int historySize) { int n = 0; for (int[] s : segments(historySize)) n += s[1] - s[0]; return n; }

  private void save() {
    try {
      file.getParentFile().mkdirs();
      StringBuilder sb = new StringBuilder("# Record video: the stretches of this game to film (action numbers)\n");
      for (int[] m : marks) sb.append(m[0] == 1 ? "start " : "stop ").append(m[1]).append('\n');
      Files.write(file.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) { /* kept in memory for this session */ }
  }
}
