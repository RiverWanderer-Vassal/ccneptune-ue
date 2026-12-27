package ccue.results;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Reads a UE game out of a VASSAL .vlog or .vsav: unzips "savedGame", undoes VASSAL's obfuscation ("!VCSK" + key),
 * splits the commands, and follows the module's own lines: a state line ("<STATE>\t<scenario>\t<history joined by
 * U+0001>") sets the history (after an undo it is shorter), and each action line ("<ACTION>\t<side>\t<encoded>")
 * appends one action. The result is the game's final history, exactly as the module would replay it.
 */
public final class GameLog {
  public final String scenarioRef;
  public final List<String> history;
  /** Number of undos seen (a state line that shortened the history). */
  public final int undos;

  private GameLog(String scenarioRef, List<String> history, int undos) { this.scenarioRef = scenarioRef; this.history = history; this.undos = undos; }

  /** The game in a .vlog/.vsav file, or null if the file holds no game of this module. */
  public static GameLog read(Path file, String stateTag, String actionTag) throws IOException {
    return parse(decode(file), stateTag, actionTag);
  }

  /** The plain command text of a VASSAL save or log; a file that isn't a zip is read as plain text (e.g. the
   *  game files headless test runs write: one state line). */
  public static String decode(Path file) throws IOException {
    byte[] head = new byte[2];
    try (InputStream in = Files.newInputStream(file)) { if (in.read(head) < 2 || head[0] != 'P' || head[1] != 'K') return new String(Files.readAllBytes(file), StandardCharsets.UTF_8); }
    byte[] raw = null;
    try (ZipInputStream z = new ZipInputStream(Files.newInputStream(file))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals("savedGame")) { raw = z.readAllBytes(); break; }
    }
    if (raw == null) throw new IOException("no savedGame in " + file);
    raw = unXz(raw);
    String s = new String(raw, StandardCharsets.ISO_8859_1);
    if (!s.startsWith("!VCSK")) return new String(raw, StandardCharsets.UTF_8);   // not obfuscated
    int key = Integer.parseInt(s.substring(5, 7), 16);
    ByteArrayOutputStream out = new ByteArrayOutputStream(s.length() / 2);
    for (int i = 7; i + 1 < s.length(); i += 2) out.write(Integer.parseInt(s.substring(i, i + 2), 16) ^ key);
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }

  /**
   * VASSAL 3.8 writes savedGame XZ-compressed (it starts FD 37 7A 58 5A 00) before the !VCSK obfuscation. Java has no
   * XZ decoder of its own, so this uses org.tukaani.xz from VASSAL's lib folder when it is on the class path (put
   * VASSAL's lib/* on the class path when summarising 3.8 files); older files pass through unchanged.
   */
  public static byte[] unXz(byte[] raw) throws IOException {
    if (raw.length < 6 || (raw[0] & 0xff) != 0xFD || raw[1] != '7' || raw[2] != 'z' || raw[3] != 'X' || raw[4] != 'Z' || raw[5] != 0) return raw;
    try {
      Class<?> xz = Class.forName("org.tukaani.xz.XZInputStream");
      try (InputStream in = (InputStream) xz.getConstructor(InputStream.class).newInstance(new ByteArrayInputStream(raw))) { return in.readAllBytes(); }
    } catch (ClassNotFoundException e) {
      throw new IOException("XZ-compressed save (VASSAL 3.8): put VASSAL's lib/xz-*.jar on the class path");
    } catch (ReflectiveOperationException e) {
      throw new IOException("XZ decoding failed: " + e);
    }
  }

  /** Follow the module's lines in decoded command text. */
  public static GameLog parse(String text, String stateTag, String actionTag) {
    String ref = null; List<String> h = null; int undos = 0;
    String sp = stateTag + "\t", ap = actionTag + "\t";
    for (String part : text.split("\u001b")) {
      String c = part.startsWith("LOG\t") ? part.substring(4) : part;
      int si = c.indexOf(sp), ai = c.indexOf(ap);
      if (si >= 0 && (ai < 0 || si < ai)) {
        String[] f = c.substring(si).split("\t", 3);
        if (f.length < 2) continue;
        List<String> nh = new ArrayList<>();
        if (f.length == 3 && !f[2].isEmpty()) for (String x : f[2].split("\u0001")) nh.add(unescape(x));
        if (h != null && nh.size() < h.size()) undos++;
        ref = unescape(f[1]); h = nh;
      } else if (ai >= 0 && h != null) {
        String[] f = c.substring(ai).split("\t", 3);
        if (f.length == 3) h.add(unescape(f[2]));
      }
    }
    return h == null ? null : new GameLog(ref, h, undos);
  }

  /** The game id when there is no dice-service id: sha256(module | scenario | first 8 actions), hex. */
  public String hashId(String module) {
    StringBuilder sb = new StringBuilder(module).append('|').append(scenarioRef);
    for (int i = 0; i < Math.min(8, history.size()); i++) sb.append('|').append(history.get(i));
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(); for (byte b : d) hex.append(String.format("%02x", b));
      return hex.toString();
    } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
  /** Vassal escapes the separators of commands nested in a log with backslashes, so a step read straight out of the
   *  file can end with them (CCN UE: the START step's seed in Mark's Rolica log 22ec58, 26 Nov 2026): they come off. */
  static String unescape(String x) { int n = x.length(); while (n > 0 && x.charAt(n - 1) == '\\') n--; return x.substring(0, n); }
}
