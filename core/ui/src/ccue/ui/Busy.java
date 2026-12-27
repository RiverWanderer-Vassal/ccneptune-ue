package ccue.ui;

import ccue.engine.Workers;
import java.awt.Component;
import java.awt.Cursor;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * A click acknowledged at once, its slow part on a worker (docs/standards.md, "Use every core; nothing slow on the
 * event thread"; the Issus game, 22 Nov 2026, where a click waited seconds and was clicked again). The control is
 * held against a second click while the work runs, the pointer shows it is working if it takes more than a moment,
 * and the result comes back on the event thread.
 */
public final class Busy {
  private Busy() { }
  /** How long before the pointer shows it is working (ms). */
  public static int CURSOR_AFTER = 150;

  /** One piece of work at a time from a place that is not a button (a board click, a key): {@link #take} refuses a
   *  second until {@link #done}. Event thread only. */
  public static final class Guard {
    private boolean busy;
    public boolean take() { if (busy) return false; busy = true; return true; }
    public void done() { busy = false; }
    public boolean busy() { return busy; }
  }

  /** Runs {@code job} on a worker for a click on {@code c} (held disabled meanwhile), then {@code done} on the event
   *  thread. {@code failed} may be null (the failure is printed). Call it on the event thread. */
  public static <T> void run(JComponent c, Callable<T> job, Consumer<T> done, Consumer<Throwable> failed) {
    boolean was = c.isEnabled();
    c.setEnabled(false);
    Component top = SwingUtilities.getRoot(c);
    Cursor before = top == null ? null : top.getCursor();
    Timer t = new Timer(CURSOR_AFTER, e -> { if (top != null) top.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)); });
    t.setRepeats(false); t.start();
    Runnable back = () -> { t.stop(); if (top != null) top.setCursor(before); c.setEnabled(was); };
    Workers.run(job, SwingUtilities::invokeLater,
        v -> { back.run(); if (done != null) done.accept(v); },
        x -> { back.run(); if (failed != null) failed.accept(x); else x.printStackTrace(); });
  }
  /** As {@link #run(JComponent, Callable, Consumer, Consumer)} with the guard instead of a component. */
  public static <T> void run(Guard g, Callable<T> job, Consumer<T> done) {
    if (!g.take()) return;
    Workers.run(job, SwingUtilities::invokeLater, v -> { g.done(); if (done != null) done.accept(v); },
        x -> { g.done(); x.printStackTrace(); });
  }
}
