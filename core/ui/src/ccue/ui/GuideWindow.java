package ccue.ui;

import java.awt.Component;
import java.util.function.Supplier;
import javax.swing.*;

/**
 * The Commander's Guide window shared by every UE multiplayer variant (standard S10; spec: project doc
 * {@code claude/ue-commanders-guide.md}). Core owns only the window: one at a time, scrollable, opened from More…,
 * from the Battle Notes, and once by itself when a team game starts. The text is the game's: each module supplies the
 * guide as HTML for the viewer's seat (CCA: {@code CommandersGuide.html}; CCN Grand Battles may add its own rules).
 */
public final class GuideWindow {
  private GuideWindow() {}
  private static JFrame frame;

  /**
   * Show (or replace) the guide.
   * @param near  component to centre on
   * @param title window title, already translated
   * @param html  the game's guide for this viewer; nothing is shown if it supplies null
   */
  public static void show(Component near, String title, Supplier<String> html) {
    String body = html.get();
    if (body == null) return;
    close();
    frame = new JFrame(title);
    JEditorPane ep = new JEditorPane("text/html", body);
    ep.setEditable(false);
    ep.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(ep);
    sp.getVerticalScrollBar().setUnitIncrement(20);
    frame.add(sp);
    frame.setSize(640, 760);
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    frame.setVisible(true);
  }

  /** Close the guide if it is open (e.g. when the game ends or another game is loaded). */
  public static void close() { if (frame != null) { frame.dispose(); frame = null; } }

  /** Whether the guide is on screen. */
  public static boolean isOpen() { return frame != null && frame.isDisplayable(); }
}
