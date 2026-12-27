package ccue.vassal;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Test reports (docs/reporting.md, "Test reports and comments"; Mark, 15 Nov 2026: "at the end of each game generate a
 * GitHub test report which should include all the logs, automatically reported"). The parts that are the same in every
 * game: the game's key, the zip of its log files, paths with the home folder as ~, the record of games sent, the send
 * (kind test, or problem for a relay from before test reports) and the copy kept when it can't be sent. What goes in the
 * report (the summary, the picture, the debug details), when it is sent and the player's choice are the game's.
 * In core (next release after v0.8.1) (from CCN UE 0.1.153–0.1.154). No game types.
 */
public final class TestReport {
  private TestReport() {}

  /** Files past this leave the zip (the relay takes a zip of up to 5 MB). */
  public static final long ZIP_LIMIT = 4_800_000L;
  /** Pictures up to this size go (the relay takes up to 2 MB). */
  public static final int PICTURE_LIMIT = 2_000_000;

  /** A game's key: six hex digits of the hash of its scenario and every action, the same on every client. */
  public static String key(String scenario, List<String> actions) {
    try {
      MessageDigest d = MessageDigest.getInstance("SHA-256");
      d.update(String.valueOf(scenario).getBytes(StandardCharsets.UTF_8));
      for (String a : actions) { d.update((byte) '\n'); d.update(a.getBytes(StandardCharsets.UTF_8)); }
      byte[] h = d.digest();
      return String.format("%02x%02x%02x", h[0], h[1], h[2]);
    } catch (Exception e) { return Integer.toHexString(actions.hashCode()); }
  }

  /** The tracker is public: this computer's home folder (the player's account name) leaves the text, as ~. */
  public static String scrub(String s) {
    String home = System.getProperty("user.home");
    return s == null || home == null || home.length() < 2 ? s : s.replace(home, "~");
  }
  /** A file's bytes for the zip: game files (.vlog, .vsav) without the players' passwords, text files (.txt, .md, .undo)
   *  without the home folder, the rest as they are. */
  public static byte[] scrub(String name, byte[] b) {
    if (RosterScrub.gameFile(name)) return RosterScrub.scrub(b);   // the players' VASSAL passwords out (fair-play.md rule 11)
    if (!(name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".undo"))) return b;
    return scrub(new String(b, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
  }

  /** The only kinds of file a report's zip holds (Mark, 13 Dec 2026: only files the module makes; the relay,
   *  fairplay-service src/filecheck.js, accepts no others): Vassal game files and the module's own text files. */
  public static final java.util.Set<String> ZIP_TYPES = java.util.Set.of("vlog", "vsav", "txt", "times", "seats", "undo", "why", "md");
  public static boolean zipType(String name) {
    int dot = name.lastIndexOf('.');
    return dot > 0 && ZIP_TYPES.contains(name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT));
  }
  /** A classic (v4) copy of the game's log, such as CCN's "<game>_v4.vlog": the same game in the old module's format, of
   *  no use to a report (Mark, 13 Dec 2026: "there is not a need to attach the v4 log"), and often the zip's largest file. */
  public static boolean v4Copy(String name) {
    return name.toLowerCase(java.util.Locale.ROOT).endsWith("_v4.vlog");
  }
  /** A file a report's zip holds: one of the {@link #ZIP_TYPES}, and not a {@link #v4Copy}. */
  public static boolean reportFile(String name) { return zipType(name) && !v4Copy(name); }

  /** The game's files: those in folder whose names start with base (its log's name) and are of a {@link #ZIP_TYPES}
   *  kind and not a v4 copy (so not the game's film, Report.html, pictures or _v4.vlog), within ZIP_LIMIT in all, plus
   *  extra entries of those kinds (e.g. "debug details.txt"), all scrubbed; a file named "… test report.zip" never goes. */
  public static byte[] zip(File folder, String base, Map<String, byte[]> extra) throws java.io.IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    long total = 0;
    try (ZipOutputStream z = new ZipOutputStream(b)) {
      File[] in = folder == null || base == null ? null : folder.listFiles();
      if (in != null) {
        Arrays.sort(in);
        for (File f : in) {
          if (!f.isFile() || !f.getName().startsWith(base) || !reportFile(f.getName())) continue;
          if (total + f.length() > ZIP_LIMIT) continue;
          z.putNextEntry(new ZipEntry(f.getName())); z.write(scrub(f.getName(), Files.readAllBytes(f.toPath()))); z.closeEntry();
          total += f.length();
        }
      }
      if (extra != null) for (Map.Entry<String, byte[]> e : extra.entrySet()) { if (!reportFile(e.getKey())) continue; z.putNextEntry(new ZipEntry(e.getKey())); z.write(scrub(e.getKey(), e.getValue())); z.closeEntry(); }
    }
    return b.toByteArray();
  }

  /** Sends a test report through the relay; a relay that knows only problems and requests (fairplay-service 0.2.0) gets it
   *  as a problem, its comments in the summary. fields: what-happened, comments, scenario, environment, game-state, debug. */
  public static ReportRelay.Result send(String module, String title, Map<String, String> fields, byte[] zip, byte[] picture) throws ReportRelay.Failed {
    return send(module, title, fields, null, zip, picture);
  }
  /** As {@link #send(String, String, Map, byte[], byte[])}, with the player's contact email (null or blank: none), which the
   *  relay keeps privately and never puts in the issue. A relay from before the {@code error} field drops it (it keeps only
   *  the fields it knows), so the trace also goes in the zip ({@link TestReportPrompt}). */
  public static ReportRelay.Result send(String module, String title, Map<String, String> fields, String email, byte[] zip, byte[] picture) throws ReportRelay.Failed {
    List<ReportRelay.Attachment> files = new ArrayList<>();
    if (zip != null) files.add(new ReportRelay.Attachment("game files.zip", zip));
    if (picture != null && picture.length < PICTURE_LIMIT) files.add(new ReportRelay.Attachment("battlefield.jpg", picture));
    Map<String, String> f = ReportRelay.fields();
    for (Map.Entry<String, String> e : fields.entrySet()) f.put(e.getKey(), scrub(e.getValue()));
    try { return ReportRelay.send(module, "test", title, f, email, files); }
    catch (ReportRelay.Failed x) {
      if (x.status != 400 || !String.valueOf(x.getMessage()).contains("kind")) throw x;
      Map<String, String> p = ReportRelay.fields(); p.putAll(f);
      p.put("what-happened", "Test report (alpha), sent at the end of a game.\n\n" + f.get("what-happened") + "\n\nPlayers' comments:\n" + f.get("comments"));
      p.remove("comments");
      return ReportRelay.send(module, "problem", title, p, email, files);
    }
  }

  /** The report kept as a zip when it can't be sent (its game files, its text, its picture); the path, or null. */
  public static String keep(File at, String title, Map<String, String> fields, byte[] zip, byte[] picture) {
    if (at == null || zip == null) return null;
    try {
      if (at.getParentFile() != null) at.getParentFile().mkdirs();
      try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(at))) {
        z.putNextEntry(new ZipEntry("game files.zip")); z.write(zip); z.closeEntry();
        StringBuilder t = new StringBuilder(title).append("\n\n");
        for (Map.Entry<String, String> e : fields.entrySet()) if (!e.getKey().equals("debug")) t.append("### ").append(e.getKey()).append("\n\n").append(scrub(e.getValue())).append("\n\n");
        z.putNextEntry(new ZipEntry("report.txt")); z.write(t.toString().getBytes(StandardCharsets.UTF_8)); z.closeEntry();
        if (picture != null) { z.putNextEntry(new ZipEntry("battlefield.jpg")); z.write(picture); z.closeEntry(); }
      }
      return at.getAbsolutePath();
    } catch (Exception e) { return null; }
  }

  /** Was this game's report sent from this computer (record: a file in the logs folder, one "key TAB issue TAB time" a line)? */
  public static boolean sent(File record, String key) {
    try { return record.isFile() && Files.readAllLines(record.toPath()).stream().anyMatch(s -> s.startsWith(key + "\t")); } catch (Exception e) { return false; }
  }
  public static void record(File record, String key, int issue) {
    try { Files.write(record.toPath(), (key + "\t" + issue + "\t" + java.time.LocalDateTime.now().withNano(0) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (Exception ignored) { }
  }
}
