package ccue.ui;

import java.awt.Frame;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One window of each kind (docs/standards.md, "One window of each kind"; Mark, 20 Nov 2026: "just stop the window
 * opening if that window is already open (this is a general core rule, surely?!)"). Asking for a window that is already
 * open brings that one to the front (restored if minimised) instead of opening a second copy.
 *
 * <pre>  OneWindow.show("buy", () -&gt; { JDialog d = new JDialog(...); ...; return d; });</pre>
 * The supplier builds the window without showing it; {@code show} shows it and forgets it once it is closed (disposed).
 * A window that must show new content when asked again (a different scenario, a different card) keeps doing that
 * itself: {@link #get} gives the open one.
 */
public final class OneWindow {
  private OneWindow() { }
  private static final Map<String, Window> OPEN = new HashMap<>();

  /** The open window of this kind, or null. */
  public static synchronized Window get(String key) {
    Window w = OPEN.get(key);
    if (w != null && !w.isDisplayable()) { OPEN.remove(key); w = null; }
    return w;
  }

  /** True when a window of this kind is open; it is then brought to the front. */
  public static boolean front(String key) {
    Window w = get(key);
    if (w == null) return false;
    if (w instanceof Frame && (((Frame) w).getExtendedState() & Frame.ICONIFIED) != 0) ((Frame) w).setExtendedState(((Frame) w).getExtendedState() & ~Frame.ICONIFIED);
    w.setVisible(true); w.toFront(); w.requestFocus();
    return true;
  }

  /** The window of this kind: the open one brought to the front, else a new one from {@code make}, shown. */
  @SuppressWarnings("unchecked")
  public static <W extends Window> W show(String key, Supplier<W> make) {
    if (front(key)) return (W) get(key);
    W w = make.get();
    if (w == null) return null;
    track(key, w);
    w.setVisible(true);
    return w;
  }

  /** Records a window the caller shows itself as the open one of its kind (forgotten once it is closed). */
  public static synchronized void track(String key, Window w) {
    OPEN.put(key, w);
    w.addWindowListener(new WindowAdapter() {
      @Override public void windowClosed(WindowEvent e) { synchronized (OneWindow.class) { if (OPEN.get(key) == w) OPEN.remove(key); } }
    });
  }
}
