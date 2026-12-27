package ccue.vassal;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The module's own name in the macOS Dock (docs/standards.md, "The module's own Dock icon"; Mark, 8 Dec 2026: "dock
 * icon name only fixable in Vassal? How about module just restart itself with the fix?"). The Dock names a Player by
 * its executable, so stock VASSAL's Players all read "java" ({@code -Xdock:name} is ignored by today's Java). Mark's
 * Mac build starts each Player through a link named after the module; this does the same from inside the module: as
 * the module loads, its Player starts a copy of itself through such a link
 * ({@code ~/Library/Application Support/CCUE/dock/<name>/<name>}, pointing at the same {@code java}), with the same
 * VM options, class path and arguments, and leaves once the copy is running. The copy carries
 * {@code -Dccue.dockNamed=1} and never restarts again.
 * <pre>  if (ccue.vassal.DockName.restart(name, "ccnue.DOCK_NAME")) return;   // first thing in the module's addTo</pre>
 * <p>Only on macOS, only on a stock VASSAL (none where {@link DockIcon#engineSetsDockIcon} is true), never headless,
 * and not when the player has turned the preference off (its stored value "false"). The cost: the module opens about
 * two seconds later, and the Module Manager no longer counts the module as open (its warning about editing a module
 * in use). The Player that leaves waits until VASSAL's launch check (one second) has passed and the copy is up, then
 * halts without writing preferences. The copy logs to VASSAL's errorLog as any Player does; its console goes to
 * {@code console.log} beside the link. Should anything fail (no link, the copy ends at once), the module simply
 * carries on in this Player under "java", and the restart is not tried again on this computer until
 * {@code failed} beside the link is removed. Never throws.</p>
 */
public final class DockName {
  private DockName() { }

  /** The system property the restarted Player carries. */
  public static final String MARK = "ccue.dockNamed";
  /** VASSAL takes a Player that ends within a second of its start for a failed launch (AbstractLaunchAction). */
  static final Duration LAUNCH_CHECK = Duration.ofMillis(2500);
  /** How long the copy must stay up before this Player leaves. */
  static final Duration COPY_UP = Duration.ofMillis(1500);

  /** What happened, for checks and the errorLog. */
  static volatile String outcome = "not tried";

  /**
   * Restarts this Player under the module's name, where that applies. Returns true when the copy is running and this
   * Player is about to halt (the caller should stop setting up); false to carry on here.
   * @param name the name for the Dock (the module's name); null or empty: VASSAL's module name
   * @param prefKey the module preference that turns this off when its stored value is "false" (null: always on)
   */
  public static boolean restart(String name, String prefKey) {
    try {
      if (!mac()) return skip("not macOS");
      if (System.getProperty(MARK) != null) return skip("restarted");
      if (DockIcon.engineSetsDockIcon()) return skip("VASSAL names the Dock");
      if (java.awt.GraphicsEnvironment.isHeadless()) return skip("headless");
      VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
      if (prefKey != null && gm != null && "false".equalsIgnoreCase(String.valueOf(gm.getPrefs().getStoredValue(prefKey)))) return skip("turned off");
      if (name == null || name.trim().isEmpty()) name = gm == null ? null : gm.getGameName();
      String safe = linkName(name);
      if (safe == null) return skip("no name");
      ProcessHandle.Info info = ProcessHandle.current().info();
      Optional<String> cmd = info.command();
      Optional<String[]> args = info.arguments();
      if (cmd.isEmpty() || args.isEmpty()) return skip("no command line");
      Path jvm = Path.of(cmd.get()).toRealPath();
      if (safe.equals(jvm.getFileName().toString())) return skip("already named");
      Path dir = Path.of(System.getProperty("user.home"), "Library", "Application Support", "CCUE", "dock", safe);
      Files.createDirectories(dir);
      if (Files.exists(dir.resolve("failed"))) return skip("failed before");
      Path link = dir.resolve(safe);
      if (Files.exists(link, LinkOption.NOFOLLOW_LINKS)) {
        if (!Files.isSymbolicLink(link) || !Files.readSymbolicLink(link).equals(jvm)) Files.delete(link);
      }
      if (!Files.exists(link, LinkOption.NOFOLLOW_LINKS)) Files.createSymbolicLink(link, jvm);
      ProcessBuilder pb = new ProcessBuilder(command(link.toString(), args.get()));
      File console = dir.resolve("console.log").toFile();
      pb.redirectOutput(console).redirectErrorStream(true).redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
      String cwd = System.getProperty("user.dir");
      if (cwd != null) pb.directory(new File(cwd));
      Process copy = pb.start();
      // stay until VASSAL's launch check has passed and the copy is up
      Instant started = info.startInstant().orElse(Instant.now());
      long wait = Math.max(COPY_UP.toMillis(), Duration.between(Instant.now(), started.plus(LAUNCH_CHECK)).toMillis());
      if (copy.waitFor(wait, java.util.concurrent.TimeUnit.MILLISECONDS)) {
        Files.writeString(dir.resolve("failed"), "The copy ended at once (exit " + copy.exitValue() + "); see console.log. Delete this file to try again.\n");
        return skip("copy ended at once");
      }
      outcome = "restarted as " + safe;
      Runtime.getRuntime().halt(0);   // no shutdown hooks: preferences stay as the copy reads them
      return true;
    }
    catch (Exception | LinkageError e) {
      return skip("error: " + e);
    }
  }

  /** Whether the restart applies on this computer (macOS with a stock Vassal): show its preference only then. */
  public static boolean offered() {
    try { return mac() && !DockIcon.engineSetsDockIcon(); } catch (Exception | LinkageError e) { return false; }
  }

  /** The command for the copy: the link, the restart mark, then this Player's own options and arguments. */
  static List<String> command(String link, String[] args) {
    List<String> c = new ArrayList<>();
    c.add(link);
    c.add("-D" + MARK + "=1");
    for (String a : args) c.add(a);
    return c;
  }

  /** A file name for the link: the name without "/" or ":" and control characters, trimmed; null when nothing is left. */
  static String linkName(String name) {
    if (name == null) return null;
    String s = name.replaceAll("[/:\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
    if (s.startsWith(".")) s = s.replaceFirst("^\\.+", "").trim();
    if (s.length() > 60) s = s.substring(0, 60).trim();
    return s.isEmpty() ? null : s;
  }

  private static boolean skip(String why) { outcome = why; return false; }

  static boolean mac() { return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("mac"); }
}
