package ccue.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * The first run of a module, one window at a time (core v0.167.0; the 30 Dec 2026 review: "First launch stacks up to
 * four windows before play": the look question, Quick setup and Start here opened together). The game lists its
 * steps in order (the look question, Quick setup, the Start Screen, Start here...); each step opens its window and calls
 * {@code next} when it closes, whatever the answer; only then does the next step open. A step that has nothing to show
 * calls {@code next} at once. Everything runs on the event thread.
 *
 * <pre>
 *   new FirstRun()
 *     .step("look", next -&gt; askLook(next))
 *     .step("setup", next -&gt; quickSetup.open(owner, ..., p -&gt; next.run()))
 *     .step("start", next -&gt; { showFront(); next.run(); })
 *     .step("startHere", next -&gt; StartHere.show(owner, host).addWindowListener(closed(next)))
 *     .run();
 * </pre>
 */
public final class FirstRun {
  /** One step: open its window, and call {@code next} once it is done with. */
  public interface Step { void open(Runnable next); }

  private final Deque<String> names = new ArrayDeque<>();
  private final Deque<Step> steps = new ArrayDeque<>();
  private final List<String> ran = new ArrayList<>();
  private String current;
  private Consumer<String> onStep = n -> { };

  /** Adds a step at the end. */
  public FirstRun step(String name, Step s) { names.add(name); steps.add(s); return this; }
  /** Told each step's name as it opens (tests, logs). */
  public FirstRun onStep(Consumer<String> c) { onStep = c; return this; }
  /** The step now open, or null. */
  public String current() { return current; }
  /** The steps opened so far, in order. */
  public List<String> ran() { return new ArrayList<>(ran); }

  /** Runs the steps in order, each after the one before is done. */
  public void run() {
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::run); return; }
    Step s = steps.poll(); String n = names.poll();
    if (s == null) { current = null; return; }
    current = n; ran.add(n); onStep.accept(n);
    boolean[] done = { false };
    s.open(() -> {
      if (done[0]) return;   // a step that reports twice moves on once
      done[0] = true;
      SwingUtilities.invokeLater(this::run);
    });
  }

  /** A window listener that runs {@code next} when the window is closed or disposed. */
  public static java.awt.event.WindowListener closed(Runnable next) {
    return new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) { next.run(); }
      @Override public void windowClosing(java.awt.event.WindowEvent e) { }
    };
  }
}
