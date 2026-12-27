package ccue.ui;

import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * A click that is never lost (Mark, 20 Nov 2026: "the first click on an image is ignored, eventually a click goes
 * through"). Swing reports mouseClicked only when the pointer does not move at all between press and release, and a
 * trackpad or a hand on the mouse nearly always moves it a pixel, so links, covers and pictures ignored many clicks.
 * Here a click is a left-button press and release both inside the component, however far the pointer moved between.
 * Standard: docs/standards.md, "Clicks are never lost".
 */
public final class Clicks {
  private Clicks() { }

  /** Runs {@code act} (with the release event) for every click on {@code c}, as above. */
  public static void on(Component c, Consumer<MouseEvent> act) {
    c.addMouseListener(new MouseAdapter() {
      boolean down;
      @Override public void mousePressed(MouseEvent e) { down = SwingUtilities.isLeftMouseButton(e); }
      @Override public void mouseReleased(MouseEvent e) {
        boolean was = down; down = false;
        if (was && SwingUtilities.isLeftMouseButton(e) && c.contains(e.getPoint())) act.accept(e);
      }
    });
  }
  /** As {@link #on(Component, Consumer)}, for an action that does not need the event. */
  public static void on(Component c, Runnable act) { on(c, e -> act.run()); }
}
