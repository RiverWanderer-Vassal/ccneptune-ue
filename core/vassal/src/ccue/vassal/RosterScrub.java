package ccue.vassal;

import VASSAL.build.module.GameState;
import VASSAL.tools.SequenceEncoder;
import VASSAL.tools.io.DeobfuscatingInputStream;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Takes the players' VASSAL passwords out of a finished game's files (Mark, 19 Nov 2026). VASSAL keys seats to the
 * password (GameModule.getUserId() is the Password preference) and writes every seated player's into each save and
 * log, in its roster's lines ("PLAYER\tpassword\tname\tside", "PYREMOVE\tpassword"), as text that is only compressed.
 * A finished game never needs them again (a replay does not look at seats), so each password becomes the lower-case
 * side it took, white space removed ("french", "allies", "french1"): "observer" for a player with no side, and
 * "french2" for a second password on the same side, so the players stay apart. Every line of a password gets the
 * same replacement, so a replay is unchanged. Files of a game still in progress (an email game) keep theirs.
 *
 * From CCN UE (19 Nov 2026). Used at game end on the game's log, and on every copy a module sends (issue and test
 * reports: IssueReporter.zip, TestReport.scrub). Rule: docs/fair-play.md rule 11.
 */
public final class RosterScrub {
  private RosterScrub() {}
  static final char ESC = 27;   // VASSAL's command separator (GameModule.COMMAND_SEPARATOR)
  static final String ADD = "PLAYER\t", REMOVE = "PYREMOVE\t", LOG = "LOG\t";

  /** An encoded game (a save's or log's "savedGame" text) with each roster password replaced. */
  public static String scrub(String encoded) {
    Map<String, String> ids = new LinkedHashMap<>();
    walk(encoded, ids, null);
    if (ids.isEmpty()) return encoded;
    Map<String, String> to = replacements(ids);
    return walk(encoded, null, to);
  }

  /** Marks a walk that removes the roster's lines instead of replacing their passwords. */
  static final Map<String, String> STRIP = java.util.Collections.unmodifiableMap(new LinkedHashMap<>());

  /**
   * An encoded game with every roster line removed: no players and no observers (Mark, 19 Nov 2026, for a module's
   * scenario set-ups, which VASSAL saves with whoever opened them while they were made). The seats are then all open.
   */
  public static String strip(String encoded) { String r = walk(encoded, null, STRIP); return r == null ? "" : r; }

  /** The passwords found, in order, each with the side it first took ("" for none). */
  public static Map<String, String> passwords(String encoded) { Map<String, String> ids = new LinkedHashMap<>(); walk(encoded, ids, null); return ids; }

  public static Map<String, String> replacements(Map<String, String> ids) {
    Map<String, String> to = new LinkedHashMap<>();
    // a password already of its replaced form ("french", "allies2": a file scrubbed before) is kept
    for (Map.Entry<String, String> e : ids.entrySet())
      if (e.getKey().matches(java.util.regex.Pattern.quote(base(e.getValue())) + "\\d*")) to.put(e.getKey(), e.getKey());
    for (Map.Entry<String, String> e : ids.entrySet()) {
      if (to.containsKey(e.getKey())) continue;
      String base = base(e.getValue()), r = base;
      for (int n = 2; ids.containsKey(r) || to.containsValue(r); n++) r = base + n;   // never another player's password or replacement
      to.put(e.getKey(), r);
    }
    LinkedHashMap<String, String> ordered = new LinkedHashMap<>();   // in the order found
    for (String id : ids.keySet()) ordered.put(id, to.get(id));
    return ordered;
  }
  /** The side, lower case, white space removed; "observer" for none (VASSAL's "&lt;observer&gt;" or empty). */
  static String base(String side) {
    String s = side == null ? "" : side.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    return s.isEmpty() || s.equals("<observer>") ? "observer" : s;
  }

  /**
   * One command's text, walked as VASSAL's GameModule.encode builds it: the command, then its sub-commands, joined by
   * ESC through a SequenceEncoder; a log entry is "LOG\t" + an encoded command. Collects (found != null) or replaces
   * (to != null); a text with nothing to change comes back as it was, so the file is otherwise untouched.
   */
  static String walk(String s, Map<String, String> found, Map<String, String> to) {
    if (s == null || s.isEmpty()) return s;
    if (s.indexOf(ESC) < 0) return leaf(s, found, to);
    SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s, ESC);
    java.util.List<String> parts = new java.util.ArrayList<>(), out = new java.util.ArrayList<>();
    while (d.hasMoreTokens()) parts.add(d.nextToken());
    boolean changed = false;
    for (int i = 0; i < parts.size(); i++) {
      String p = parts.get(i), q = walk(p, found, to);   // a token without ESC is a single command (walk hands it to leaf)
      if (q == null) { changed = true; if (i == 0) out.add(""); continue; }   // stripped: the command itself becomes empty, a sub-command goes
      out.add(q); changed |= !q.equals(p);
    }
    if (!changed) return s;
    SequenceEncoder se = new SequenceEncoder(out.get(0), ESC);
    for (int i = 1; i < out.size(); i++) se.append(out.get(i));
    return se.getValue();
  }

  static String leaf(String s, Map<String, String> found, Map<String, String> to) {
    if (s == null) return s;
    if (s.startsWith(LOG)) { String in = s.substring(LOG.length()), r = walk(in, found, to); if (r == null) r = ""; return r.equals(in) ? s : LOG + r; }
    if (to == STRIP) return s.startsWith(ADD) || s.startsWith(REMOVE) ? null : s;
    if (s.startsWith(ADD)) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(ADD.length()), '\t');
      String id = d.nextToken(""), name = d.nextToken(""), side = d.nextToken("");
      if (found != null) { found.putIfAbsent(id, side); return s; }
      String r = to.get(id); if (r == null || r.equals(id)) return s;
      return ADD + new SequenceEncoder('\t').append(r).append(name).append(side).getValue();
    }
    if (s.startsWith(REMOVE)) {
      String id = s.substring(REMOVE.length());
      if (found != null) { found.putIfAbsent(id, ""); return s; }
      String r = to.get(id); return r == null ? s : REMOVE + r;
    }
    return s;
  }

  /**
   * A VASSAL save or log (.vsav, .vlog), as bytes, with its roster passwords replaced; the same array when there is
   * nothing to replace (or it is not a VASSAL game file). The zip's other entries are copied as they are, and the game
   * is written as the file had it (VASSAL 3.8's compression, or the older obfuscation).
   */
  public static byte[] scrub(byte[] file) { return rewrite(file, RosterScrub::scrub); }
  /** The same, with every roster line removed ({@link #strip(String)}): for scenario set-ups. */
  public static byte[] strip(byte[] file) { return rewrite(file, RosterScrub::strip); }

  /**
   * An exported file (a log or save written for another module) with its seats set by the export rule
   * ({@link ccue.vlog.Seats}; Mark, 2 Dec 2026): every side of the target module's roster is locked with its own strong
   * random id, a side a player took under that player's name; observers go; no player's id stays in the file. taken:
   * the UE game's seats (for their names); sides: the target module's roster
   * ({@code Seats.sides(buildFile)}). Throws when the file is not a game VASSAL can read: an export must not go out
   * with the wrong seats.
   */
  public static byte[] reseat(byte[] file, java.util.List<ccue.vlog.Seats.Seat> taken, java.util.List<String> sides) throws IOException {
    try { return rewriteStrict(file, t -> ccue.vlog.Seats.apply(t, taken, sides)); }
    catch (RuntimeException e) { throw new IOException("the seats could not be set: " + e.getMessage(), e); }
  }
  /** The same, rewriting the file in place; true when it changed. */
  public static boolean reseatFile(File f, java.util.List<ccue.vlog.Seats.Seat> taken, java.util.List<String> sides) throws IOException {
    return replace(f, reseat(Files.readAllBytes(f.toPath()), taken, sides));
  }

  static byte[] rewrite(byte[] file, java.util.function.UnaryOperator<String> how) {
    try { return rewriteStrict(file, how); }
    catch (IOException | RuntimeException e) { return file; }   // not a game file VASSAL wrote: as it is
  }
  static byte[] rewriteStrict(byte[] file, java.util.function.UnaryOperator<String> how) throws IOException {
    {
      byte[] raw = entry(file, GameState.SAVEFILE_ZIP_ENTRY);
      if (raw == null) throw new IOException("no savedGame in the file");
      String text = read(new DeobfuscatingInputStream(new java.io.ByteArrayInputStream(raw)));
      String clean = how.apply(text);
      if (clean.equals(text)) return file;
      boolean obfuscated = raw.length >= 5 && new String(raw, 0, 5, StandardCharsets.ISO_8859_1).equals("!VCSK"),
        compressed = raw.length >= 6 && (raw[0] & 0xff) == 0xFD && raw[1] == '7' && raw[2] == 'z' && raw[3] == 'X' && raw[4] == 'Z';
      ByteArrayOutputStream b = new ByteArrayOutputStream();
      try (ZipInputStream z = new ZipInputStream(new java.io.ByteArrayInputStream(file)); ZipOutputStream o = new ZipOutputStream(b)) {
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
          o.putNextEntry(new ZipEntry(e.getName()));
          if (e.getName().equals(GameState.SAVEFILE_ZIP_ENTRY)) {
            if (obfuscated) o.write(obfuscate(clean.getBytes(StandardCharsets.UTF_8)));   // as the file had it (VASSAL 3.8's own obfuscator now compresses instead)
            else { OutputStream c = compressed ? GameState.compressSavedGame(new NoClose(o)) : new NoClose(o); c.write(clean.getBytes(StandardCharsets.UTF_8)); c.close(); }
          } else z.transferTo(o);
          o.closeEntry();
        }
      }
      return b.toByteArray();
    }
  }

  /** VASSAL's older obfuscated form: "!VCSK", a key byte in hex, then each byte XOR the key in hex. */
  static byte[] obfuscate(byte[] b) {
    int key = new java.security.SecureRandom().nextInt(256);
    StringBuilder t = new StringBuilder(7 + 2 * b.length).append("!VCSK").append(String.format("%02x", key));
    for (byte x : b) t.append(String.format("%02x", (x ^ key) & 0xff));
    return t.toString().getBytes(StandardCharsets.ISO_8859_1);
  }

  static byte[] entry(byte[] zip, String name) throws IOException {
    try (ZipInputStream z = new ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals(name)) return z.readAllBytes();
    }
    return null;
  }

  /** A scenario set-up (or any save) rewritten in place with every roster line removed; true when it changed. */
  public static boolean stripFile(File f) throws IOException { return replace(f, strip(Files.readAllBytes(f.toPath()))); }

  /** A save or log rewritten in place with its roster passwords replaced; true when it changed. */
  public static boolean scrubFile(File f) throws IOException {
    byte[] in = Files.readAllBytes(f.toPath()); return replace(f, scrub(in)) ;
  }
  static boolean replace(File f, byte[] out) throws IOException {
    if (out == null) return false;
    if (java.util.Arrays.equals(out, Files.readAllBytes(f.toPath()))) return false;
    File tmp = File.createTempFile("ccue-scrub", ".tmp", f.getParentFile());
    try { Files.write(tmp.toPath(), out); Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    finally { tmp.delete(); }
    return true;
  }

  /** Is this a name of a VASSAL game file (.vlog, .vsav)? */
  public static boolean gameFile(String name) { String n = name.toLowerCase(Locale.ROOT); return n.endsWith(".vlog") || n.endsWith(".vsav"); }

  static String savedGame(byte[] file) throws IOException {
    byte[] raw = entry(file, GameState.SAVEFILE_ZIP_ENTRY);
    return raw == null ? null : read(new DeobfuscatingInputStream(new java.io.ByteArrayInputStream(raw)));
  }

  /** Strips every roster line from the set-ups given (files or folders, searched for .vsav): java ccue.vassal.RosterScrub strip &lt;path&gt;... */
  public static void main(String[] a) throws IOException {
    if (a.length < 2 || !a[0].equals("strip")) { System.err.println("usage: RosterScrub strip <file or folder>..."); System.exit(2); }
    int seen = 0, changed = 0;
    for (int i = 1; i < a.length; i++) {
      java.util.List<java.nio.file.Path> ps;
      try (java.util.stream.Stream<java.nio.file.Path> w = Files.walk(new File(a[i]).toPath())) {
        ps = w.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".vsav") && !p.toString().contains("__MACOSX")).sorted().collect(java.util.stream.Collectors.toList());
      }
      for (java.nio.file.Path p : ps) { seen++; if (stripFile(p.toFile())) changed++; }
    }
    System.out.println("set-ups: " + seen + ", stripped: " + changed);
  }

  /** The roster passwords a file still holds (for checks; never shown to a player). */
  public static Map<String, String> passwords(File f) throws IOException {
    String t = savedGame(Files.readAllBytes(f.toPath())); return t == null ? new LinkedHashMap<>() : passwords(t);
  }

  private static String read(InputStream in) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream(); in.transferTo(b); return b.toString(StandardCharsets.UTF_8);
  }
  /** Lets the compressor finish its stream without closing the zip around it. */
  private static final class NoClose extends java.io.FilterOutputStream {
    NoClose(OutputStream o) { super(o); }
    @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
    @Override public void close() throws IOException { flush(); }
  }
}
