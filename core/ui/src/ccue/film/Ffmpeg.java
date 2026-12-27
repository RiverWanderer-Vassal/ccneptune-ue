package ccue.film;

import java.io.File;
import java.util.*;

/** Where ffmpeg is on the player's computer (films are made with it; Make video is greyed with install advice when it is
 *  missing): the one the player pointed to (kept in the module's preferences), a system property, the PATH, then the
 *  usual install places (Homebrew, /usr/local, Windows, the home folder's bin, Applications and Downloads). */
public final class Ffmpeg {
  private final String prefsNode, property; private Boolean have;
  /** @param prefsNode the module's preferences node ("ccnue/film", "ccaue/report"); @param property a system property
   *  naming an ffmpeg to use ("ccnue.ffmpeg"). */
  public Ffmpeg(String prefsNode, String property) { this.prefsNode = prefsNode; this.property = property; }
  /** ffmpeg is installed (checked once per session). */
  public synchronized boolean available() { if (have == null) have = path() != null; return have; }
  /** The ffmpeg the player pointed to, kept for every later session; false if it cannot be run. */
  public synchronized boolean use(File f) {
    if (f == null || !f.canExecute()) return false;
    java.util.prefs.Preferences.userRoot().node(prefsNode).put("ffmpeg", f.getAbsolutePath()); have = null; return available();
  }
  /** ffmpeg's path, or null. */
  public String path() {
    String exe = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "ffmpeg.exe" : "ffmpeg";
    String own = property == null ? null : System.getProperty(property); if (own != null && new File(own).canExecute()) return own;
    String chosen = java.util.prefs.Preferences.userRoot().node(prefsNode).get("ffmpeg", null);
    if (chosen != null && new File(chosen).canExecute()) return chosen;
    List<String> dirs = new ArrayList<>(Arrays.asList(System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)));
    dirs.addAll(Arrays.asList("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "C:\\ffmpeg\\bin", "C:\\Program Files\\ffmpeg\\bin"));
    String home = System.getProperty("user.home", "");
    dirs.addAll(Arrays.asList(home + "/bin", home + "/Applications", "/Applications", home + "/ffmpeg", home + "/Downloads"));
    for (String d : dirs) { File f = new File(d, exe); if (!d.isEmpty() && f.canExecute()) return f.getPath(); }
    return null;
  }
}
