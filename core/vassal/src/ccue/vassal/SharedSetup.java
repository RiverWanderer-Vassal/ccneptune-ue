package ccue.vassal;

import ccue.setup.Profile;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Another UE module's Quick setup answers on this computer (Mark, 29 Dec 2026: "the setup - use another ccue module's
 * entries as a default, where equivalent"). Every UE module keeps its answers in its own Vassal preferences file, under
 * {@code <prefix>.QUICK_SETUP} (QuickSetupLink), with the names beside them. This reads those files, read only: the
 * answers last saved in another module win. A module that only skipped its setup has nothing to share.
 *
 * <p>The folder is read once, in the background, as the module starts; the Quick setup waits for it a moment at most.
 */
final class SharedSetup {
  private SharedSetup() { }

  static final Pattern KEY = Pattern.compile("([A-Za-z0-9_]+)\\.QUICK_SETUP");
  /** A preferences file bigger than this is no UE module's (they are a few kilobytes). */
  static final long MAX_BYTES = 1 << 20;

  private static volatile CompletableFuture<Profile> search;

  /** Starts reading Vassal's preferences folder in the background (once a run). */
  static void start(String ownPrefix) {
    if (search != null) return;
    synchronized (SharedSetup.class) {
      if (search != null) return;
      search = CompletableFuture.supplyAsync(() -> {
        try { return find(VASSAL.Info.getPrefsDir(), ownPrefix); } catch (Exception | LinkageError e) { return null; }
      });
    }
  }

  /** The answers found, or null (none, or not read within {@code waitMs}). A copy: the caller may change it. */
  static Profile found(String ownPrefix, long waitMs) {
    start(ownPrefix);
    try { Profile p = search.get(waitMs, TimeUnit.MILLISECONDS); if (p == null) return null; Profile c = p.copy(); c.sharedFrom = p.sharedFrom; c.lookStored = p.lookStored; return c; } catch (Exception e) { return null; }
  }

  /** The answers last saved by a UE module other than {@code ownPrefix}'s in {@code dir}, with its names; null if none. */
  static Profile find(File dir, String ownPrefix) {
    File[] files = dir == null ? null : dir.listFiles();
    if (files == null) return null;
    Profile best = null; long bestTime = Long.MIN_VALUE;
    for (File f : files) {
      if (!f.isFile() || f.length() > MAX_BYTES || f.lastModified() <= bestTime) continue;
      Profile p = read(f, ownPrefix);
      if (p != null) { best = p; bestTime = f.lastModified(); }
    }
    return best;
  }

  /** One preferences file's Quick setup answers (not {@code ownPrefix}'s, not a skip), or null. */
  static Profile read(File f, String ownPrefix) {
    Properties props = new Properties();
    try (InputStream in = Files.newInputStream(f.toPath())) { props.load(in); } catch (Exception e) { return null; }
    for (String k : props.stringPropertyNames()) {
      Matcher m = KEY.matcher(k);
      if (!m.matches() || m.group(1).equals(ownPrefix)) continue;
      String v = props.getProperty(k, "").trim();
      if (v.isEmpty() || "skipped".equals(v)) continue;
      Profile p = Profile.decode(v);
      boolean look = p.lookStored;
      for (String[] n : QuickSetupLink.NAME_PREFS) { String x = props.getProperty(m.group(1) + "." + n[1]); if (x != null) p.set(n[0], x); }
      p.lookStored = look;
      p.sharedFrom = moduleName(f.getName());
      return p;
    }
    return null;
  }

  /** The module's name from its preferences file's name (Vassal's {@code Prefs.sanitize} writes each other character
   *  as {@code _XX_}, its hex code). */
  static String moduleName(String file) {
    Matcher m = Pattern.compile("_([0-9A-Fa-f]{2})_").matcher(file);
    StringBuffer b = new StringBuffer();
    while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
    m.appendTail(b);
    return b.toString();
  }
}
