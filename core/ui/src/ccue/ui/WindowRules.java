package ccue.ui;

import java.awt.*;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * No window of the module stands above another program's windows (docs/standards.md, "Module windows stay with the
 * module"; Mark, Issus Epic, 21 Nov 2026: "any child window of the app should never stay above a window not associated
 * with the module ... including the pointer"). {@link #install} clears "always on top" from every window as it opens,
 * including Swing's own heavyweight popups (which set it on themselves: a hover card that reached past its window floated
 * over other programs). {@link #violations} lists what breaks the rule now, for harness checks.
 */
public final class WindowRules {
  private WindowRules() { }
  private static boolean installed;
  /** Windows cleared so far this session (the harness reads it). */
  public static int cleared;
  /** Message boxes fitted to the screen so far (the harness reads it). */
  public static int fitted;

  public static synchronized void install() {
    if (installed) return;
    installed = true;
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      try {
        if (e.getID() != WindowEvent.WINDOW_OPENED && e.getID() != WindowEvent.WINDOW_ACTIVATED) return;
        Window w = ((WindowEvent) e).getWindow();
        if (w != null && w.isAlwaysOnTop()) { w.setAlwaysOnTop(false); cleared++; }
      } catch (RuntimeException ex) { /* a courtesy: never an error for the player */ }
    }, AWTEvent.WINDOW_EVENT_MASK);
    // a message box's text fits the screen (FitText; Mark, 22 Nov 2026): done as the option pane goes into its dialog,
    // before the dialog is laid out, so it never shows at the wrong width first
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      try {
        if (e.getID() != java.awt.event.ContainerEvent.COMPONENT_ADDED) return;
        Component c = ((java.awt.event.ContainerEvent) e).getChild();
        if (c instanceof javax.swing.JOptionPane) { FitText.fit((javax.swing.JOptionPane) c); fitted++; }
      } catch (RuntimeException ex) { }
    }, AWTEvent.CONTAINER_EVENT_MASK);
    for (Window w : Window.getWindows()) try { if (w.isAlwaysOnTop()) { w.setAlwaysOnTop(false); cleared++; } } catch (RuntimeException ex) { }
  }

  /** The showing windows that break the rule: always on top. */
  public static List<String> violations() {
    List<String> l = new ArrayList<>();
    for (Window w : Window.getWindows()) if (w.isShowing() && w.isAlwaysOnTop()) l.add(w.getClass().getName() + (w.getName() == null ? "" : " " + w.getName()) + ": always on top");
    return l;
  }
}
