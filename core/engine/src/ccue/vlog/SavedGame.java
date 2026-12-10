package ccue.vlog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * A VASSAL save or log file (.vsav, .vlog): a zip of savedGame (the game text, obfuscated "!VCSK" + key + hex),
 * savedata and moduledata. The game text is one ESC-delimited sequence: begin_save, the state entries, end_save, then
 * one "LOG\t" + command entry per logged step. Entries may nest (a compound command is itself an ESC sequence).
 * VASSAL 3.8 may XZ-compress savedGame; reading those needs VASSAL's lib/xz-*.jar on the class path (as GameLog does).
 * Logs written here are not compressed, which VASSAL reads as well.
 */
public final class SavedGame {
  public static final char ESC = '\u001b';
  private SavedGame() {}

  /** The game text of a save or log file. */
  public static String text(byte[] zip) throws IOException {
    try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
        if (!e.getName().equals("savedGame")) continue;
        String raw = new String(ccue.results.GameLog.unXz(z.readAllBytes()), StandardCharsets.ISO_8859_1);   // VASSAL 3.8 may XZ-compress it
        if (!raw.startsWith("!VCSK")) return new String(raw.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
        int key = Integer.parseInt(raw.substring(5, 7), 16); String h = raw.substring(7).trim();
        byte[] b = new byte[h.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16) ^ key);
        return new String(b, StandardCharsets.UTF_8);
      }
    }
    throw new IOException("no savedGame in the file");
  }

  /** A file entry by name (e.g. a set-up save inside a module), or null. */
  public static byte[] entry(byte[] zip, String name) throws IOException {
    try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals(name)) return z.readAllBytes();
    }
    return null;
  }

  /** The top-level entries of a game text. */
  public static List<String> entries(String text) { return Seq.split(text, ESC); }

  /** Every entry, with nested (compound) entries opened, in order. */
  public static List<String> flat(String text) { List<String> l = new ArrayList<>(); for (String e : entries(text)) flatten(e, l); return l; }
  public static void flatten(String s, List<String> into) {
    if (s.indexOf(ESC) < 0) { into.add(s); return; }
    for (String e : Seq.split(s, ESC)) flatten(e, into);
  }

  /** The game text of a set-up save followed by log entries ("LOG\t" + each command), escaped as VASSAL does. */
  public static String withLog(String setupText, List<String> commands) {
    String t = setupText.endsWith("\n") ? setupText.substring(0, setupText.length() - 1) : setupText;
    if (!entries(t).get(entries(t).size() - 1).equals("end_save")) throw new IllegalArgumentException("the set-up does not end with end_save");
    StringBuilder b = new StringBuilder(t);
    for (String c : commands) b.append(Seq.join(ESC, "x", "LOG\t" + c).substring(1));
    return b.toString();
  }

  /** Write a .vlog: the game text, a savedata stamped with the module version, and the module's moduledata. */
  public static void write(OutputStream out, String gameText, String moduledata, String vassalVersion) throws IOException {
    try (ZipOutputStream z = new ZipOutputStream(out)) {
      z.putNextEntry(new ZipEntry("savedGame")); z.write(obfuscate(gameText)); z.closeEntry();
      writeRest(z, moduledata, vassalVersion);
    }
  }

  /**
   * A .vlog written as it goes: the set-up first, then each log entry as it is made, so a long game never sits in
   * memory whole (each piece change carries two full piece states, often tens of KB each). close() finishes the file.
   */
  public static final class LogWriter implements java.io.Closeable, java.util.function.Consumer<String> {
    private final ZipOutputStream z; private final String moduledata, vassalVersion; private final byte[] buf = new byte[16384]; private int n;
    public int entries;
    public LogWriter(OutputStream out, String setupText, String moduledata, String vassalVersion) throws IOException {
      String t = setupText.endsWith("\n") ? setupText.substring(0, setupText.length() - 1) : setupText;
      List<String> e = entries(t);
      if (e.isEmpty() || !e.get(e.size() - 1).equals("end_save")) throw new IllegalArgumentException("the set-up does not end with end_save");
      this.moduledata = moduledata; this.vassalVersion = vassalVersion;
      z = new ZipOutputStream(out); z.putNextEntry(new ZipEntry("savedGame"));
      raw("!VCSK" + String.format("%02x", KEY)); hex(t);
    }
    /** One log entry (a command: CHAT…, M/…, D/…, +/…, -/…). */
    public void accept(String command) {
      try { hex(Seq.join(ESC, "x", "LOG\t" + command).substring(1)); entries++; } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private void raw(String ascii) throws IOException { for (int i = 0; i < ascii.length(); i++) put((byte) ascii.charAt(i)); }
    private void hex(String text) throws IOException {
      for (byte x : text.getBytes(StandardCharsets.UTF_8)) { int v = (x ^ KEY) & 0xff; put((byte) Character.forDigit(v >> 4, 16)); put((byte) Character.forDigit(v & 15, 16)); }
    }
    private void put(byte b) throws IOException { if (n == buf.length) { z.write(buf, 0, n); n = 0; } buf[n++] = b; }
    @Override public void close() throws IOException {
      if (n > 0) { z.write(buf, 0, n); n = 0; }
      z.closeEntry(); writeRest(z, moduledata, vassalVersion); z.finish(); z.flush();
    }
  }

  static final int KEY = 0x5a;

  private static void writeRest(ZipOutputStream z, String moduledata, String vassalVersion) throws IOException {
    String version = moduledata.replaceAll("(?s).*<version>([^<]*)</version>.*", "$1");
    String savedata = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<data version=\"1\">\n  <version>" + version
        + "</version>\n  <extra1/>\n  <extra2/>\n  <VassalVersion>" + vassalVersion + "</VassalVersion>\n  <dateSaved>" + System.currentTimeMillis() + "</dateSaved>\n</data>\n";
    z.putNextEntry(new ZipEntry("savedata")); z.write(savedata.getBytes(StandardCharsets.UTF_8)); z.closeEntry();
    z.putNextEntry(new ZipEntry("moduledata")); z.write(moduledata.getBytes(StandardCharsets.UTF_8)); z.closeEntry();
  }

  static byte[] obfuscate(String text) {
    byte[] b = text.getBytes(StandardCharsets.UTF_8); int key = KEY;
    StringBuilder s = new StringBuilder(b.length * 2 + 7).append("!VCSK").append(String.format("%02x", key));
    for (byte x : b) { int v = (x ^ key) & 0xff; s.append(Character.forDigit(v >> 4, 16)).append(Character.forDigit(v & 15, 16)); }
    return s.toString().getBytes(StandardCharsets.ISO_8859_1);
  }
}
