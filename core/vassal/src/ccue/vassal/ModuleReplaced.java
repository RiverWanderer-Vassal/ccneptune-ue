package ccue.vassal;

import java.awt.Component;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * The module file was replaced while VASSAL had it open (docs/workflow.md, "Delivering the .vmod"; CCA Issus game, Mark
 * 19 Nov 2026). VASSAL reads a module's classes from the file when each is first used, so after the file changes a class
 * needed later fails with a {@code NoClassDefFoundError} over a {@code ZipException} ("invalid LOC header"), and that part
 * of the game silently does not happen. Not a bug to report: only a restart helps. A game's error handler asks
 * {@link #is} first and, if so, shows {@link #notice} instead of a report. Game-neutral: the game passes its words.
 */
public final class ModuleReplaced {
  private ModuleReplaced() {}
  private static final AtomicBoolean SHOWN = new AtomicBoolean();

  /** True when the error is a class that could not be read from a changed module file. */
  public static boolean is(Throwable thrown) {
    boolean noClass = false, zip = false;
    java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    for (Throwable t = thrown; t != null && seen.add(t); t = t.getCause()) {
      if (t instanceof NoClassDefFoundError || t instanceof ClassNotFoundException) noClass = true;
      if (t instanceof java.util.zip.ZipException || String.valueOf(t.getMessage()).contains("LOC header")) zip = true;
    }
    return noClass && zip;
  }

  /**
   * Once a session: the text in the chat (warn) and in a message over the window. The text should say to save, quit
   * VASSAL and start it again (a game key such as {@code ui.bug.moduleReplaced}).
   */
  public static void notice(Component owner, String title, String text, Consumer<String> warn) {
    if (!SHOWN.compareAndSet(false, true)) return;
    SwingUtilities.invokeLater(() -> {
      if (warn != null) warn.accept(text);
      JOptionPane.showMessageDialog(owner, text, title, JOptionPane.WARNING_MESSAGE);
    });
  }
}
