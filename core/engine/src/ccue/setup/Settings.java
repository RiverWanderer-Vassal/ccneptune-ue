package ccue.setup;

import java.util.Locale;

/**
 * What player text calls Vassal's Preferences (Mark, 18 Dec 2026). On macOS 13 and later the application menu's item
 * reads "Settings…" (macOS names it); older Macs show "Preferences…", and Windows and Linux have File › Preferences.
 * Mirrors vassal-base's vbase.ui.Settings. Player-facing text uses {@link #name()} or {@link #where()}, never a bare
 * "Preferences".
 */
public final class Settings {
  private Settings() { }

  /** "Settings" on macOS 13 and later, else "Preferences". */
  public static String name() { return name(System.getProperty("os.name", ""), System.getProperty("os.version", "")); }

  /** Where to find it: "Settings (Cmd+,)" or "Preferences (Cmd+,)" on a Mac, "File › Preferences" elsewhere. */
  public static String where() { return where(System.getProperty("os.name", ""), System.getProperty("os.version", "")); }

  static boolean mac(String os) { return os.toLowerCase(Locale.ROOT).contains("mac"); }

  public static String name(String os, String version) {
    if (!mac(os)) return "Preferences";
    int major = 0;
    try { major = Integer.parseInt(version.trim().split("\\.")[0]); } catch (RuntimeException e) { /* unknown: older */ }
    return major >= 13 ? "Settings" : "Preferences";
  }

  public static String where(String os, String version) {
    return mac(os) ? name(os, version) + " (Cmd+,)" : "File \u203a Preferences";
  }
}
