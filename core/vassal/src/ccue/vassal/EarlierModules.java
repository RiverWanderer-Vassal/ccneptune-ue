// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.vassal;

import java.io.File;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Whether this computer has a game's classic Vassal module, so the Quick setup starts on "Like the classic module" and the
 * Classic Vassal look (Napoleonics' and Ancients' EarlierModules moved into core; Mark, 19 Dec 2026: "let this be the
 * default if a vassal module for v4 ... is detected on the user's machine", "keep the recommendation on UE").
 *
 * <p>Two looks, cheapest first, both off the event thread: Vassal's preferences folder (a module opened even once leaves
 * a preferences file named after it), then Vassal's module library (the Module Manager's list), each .vmod's moduledata
 * name read from its zip. Never reads, writes or changes anything else of Vassal's. Game-neutral: the game gives the
 * classic module's names, file-name hints to try first, and an entry only its own module holds (to skip it).
 */
public final class EarlierModules {
  final String[] names, hints; final String ownEntry;
  private volatile CompletableFuture<Boolean> search;

  /** {@code names}: the classic module's names as its buildFiles give them; {@code hints}: lower-case parts of likely file
   *  names; {@code ownEntry}: a zip entry of this module itself (e.g. "ccsbue/vassal/CCSBUEModule.class"). */
  public EarlierModules(String[] names, String[] hints, String ownEntry) { this.names = names; this.hints = hints; this.ownEntry = ownEntry; }

  /** Starts the search in the background (once); call early, so the answer is there when the Quick setup opens. */
  public void start() {
    if (search != null) return;
    synchronized (this) { if (search == null) search = CompletableFuture.supplyAsync(this::find); }
  }
  /** Whether the classic module was found (false: none, or the search not done within {@code waitMs}). */
  public boolean found(long waitMs) {
    start();
    try { return Boolean.TRUE.equals(search.get(waitMs, TimeUnit.MILLISECONDS)); } catch (Exception e) { return false; }
  }

  boolean find() {
    try { return fromPrefsFiles(VASSAL.Info.getPrefsDir()) || fromLibrary(libraryModules()); }
    catch (Exception | LinkageError e) { return false; }
  }
  boolean fromPrefsFiles(File dir) {
    if (dir == null) return false;
    for (String n : names) if (new File(dir, VASSAL.preferences.Prefs.sanitize(n)).isFile()) return true;
    return false;
  }
  /** Whether one of these files is the classic module (by its moduledata name). */
  public boolean fromLibrary(List<File> files) {
    List<File> likely = new ArrayList<>(), rest = new ArrayList<>();
    for (File f : files) {
      String n = f.getName().toLowerCase(Locale.ROOT);
      if (!n.endsWith(".vmod")) continue;
      boolean hit = false; for (String h : hints) if (n.contains(h)) hit = true;
      (hit ? likely : rest).add(f);
    }
    likely.addAll(rest);
    for (File f : likely) {
      if (!f.isFile()) continue;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        if (ownEntry != null && z.getEntry(ownEntry) != null) continue;   // this module itself, any build
        java.util.zip.ZipEntry md = z.getEntry("moduledata"); if (md == null) continue;
        String text = new String(z.getInputStream(md).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<name>([^<]*)</name>").matcher(text);
        if (m.find()) { String name = m.group(1).trim().replace("&amp;", "&"); for (String n : names) if (n.equalsIgnoreCase(name)) return true; }
      } catch (Exception e) { /* not a readable module: the next */ }
    }
    return false;
  }
  /** The .vmod files in Vassal's module library (the Module Manager's list), read only. */
  static List<File> libraryModules() {
    Set<String> paths = new LinkedHashSet<>();
    try {
      VASSAL.preferences.Prefs g = VASSAL.preferences.Prefs.getGlobalPrefs();
      for (String key : new String[] { "Modules", "modules" }) {
        String list = g.getStoredValue(key);
        if (list != null && !list.isEmpty()) for (String p : VASSAL.configure.StringArrayConfigurer.stringToArray(list)) if (p != null && !p.isEmpty()) paths.add(p);
      }
    } catch (Exception | LinkageError e) { /* no library known */ }
    List<File> out = new ArrayList<>();
    for (String p : paths) out.add(new File(p));
    return out;
  }
}
