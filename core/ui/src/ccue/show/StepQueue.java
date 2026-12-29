package ccue.show;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * One queue for every step a game takes in: the player's click, the computer player, the other player's command, a
 * game room, a log stepped through (docs/standards.md, "A cause is seen before its effect"; Mark, 14 Dec 2026). A step
 * is applied only once the step before it has been shown: the board has taken it in and is no longer showing it (its
 * dice landed, hits fallen, moves made, sounds heard), and a moment has passed so a step with nothing to animate is still
 * seen. Steps that arrive meanwhile wait, in order. More than {@code backlog} waiting (a log stepped to its end, a long
 * catch-up) are applied at once and shown as they stand, one jump by one rule.
 *
 * <p>The game supplies how a step is applied ({@code apply}) and whether the board is still showing ({@code showing});
 * core holds no game types. Call it on the event thread. A Swing timer ticks the queue at the table; a test or a film
 * may tick it by hand ({@link #tick()}) with its own clock.
 *
 * <p>{@link #flush()} applies every waiting step now, in order: before a save, an undo, a load that keeps them, or the
 * player's own step, so nothing ever acts on a position missing a step already received. {@link #clear()} drops them (a
 * load that replaces the game).
 */
public final class StepQueue<S> {
  /** The board's side: is the last step still being shown, or not yet taken in? */
  public interface Gate { boolean showing(); }

  private final ArrayDeque<S> waiting = new ArrayDeque<>();
  private final Gate gate;
  private final Consumer<S> apply;
  private final int backlog, gapMs;
  private final LongSupplier now;
  private long last = Long.MIN_VALUE / 2, headSince = Long.MIN_VALUE;
  private long maxWaitMs = 9000;
  private javax.swing.Timer timer;
  private boolean useTimer = true;
  private BooleanSupplier enabled = () -> true;
  private Runnable onApplied = () -> { };

  /** {@code backlog}: more waiting than this are applied at once; {@code gapMs}: the least time between two steps applied
   *  from the queue. Times from {@link Clock}. */
  public StepQueue(Gate gate, Consumer<S> apply, int backlog, int gapMs) { this(gate, apply, backlog, gapMs, Clock::now); }
  public StepQueue(Gate gate, Consumer<S> apply, int backlog, int gapMs, LongSupplier now) {
    this.gate = gate; this.apply = apply; this.backlog = backlog; this.gapMs = gapMs; this.now = now;
  }
  /** Whether steps wait their turn at all (off: each applied as it comes, e.g. with animation off). Default on. */
  public StepQueue<S> enabledWhen(BooleanSupplier on) { enabled = on == null ? () -> true : on; return this; }
  /** The longest a step waits for the board (a safety net if the board never says it is done; default 9 s, as the old
   *  holds): then it is applied anyway. */
  public StepQueue<S> maxWait(long ms) { maxWaitMs = ms; return this; }
  /** No Swing timer: the owner calls {@link #tick()} (tests, films). */
  public StepQueue<S> manual() { useTimer = false; return this; }
  /** Run after each step is applied (from the queue or at once): a recorder, a refresh. */
  public StepQueue<S> onApplied(Runnable r) { onApplied = r == null ? () -> { } : r; return this; }

  /** A step comes in: applied now if nothing waits and the board has shown the last, else queued. */
  public void offer(S step) {
    if (!enabled.getAsBoolean()) { flush(); applyNow(step); return; }
    if (!waiting.isEmpty() || busy()) { if (waiting.isEmpty()) headSince = now.getAsLong(); waiting.add(step); start(); return; }
    applyNow(step);
  }
  /** Steps are waiting (a board counts itself busy meanwhile, so whatever waits on it waits for them too). */
  public boolean waiting() { return !waiting.isEmpty(); }
  public int size() { return waiting.size(); }
  /**
   * The waiting steps, oldest first, as a copy: nothing is applied. A game's save (Vassal's {@code getRestoreCommand})
   * holds its history plus these, never {@link #flush()}: Vassal calls it from {@code GameState.setModified}, which core
   * LogSaver calls after every log write, so a flush there applied every waiting step at once (CCM, 29 Dec 2026).
   */
  public java.util.List<S> pending() { return new java.util.ArrayList<>(waiting); }
  /** Every waiting step applied now, in order. A step that throws leaves the rest waiting, the timer still running. */
  public void flush() {
    try { while (!waiting.isEmpty()) applyNow(waiting.poll()); }
    finally { if (waiting.isEmpty()) stop(); else { headSince = now.getAsLong(); start(); } }
  }
  /** The waiting steps dropped (the game replaced by a load that holds them, or another game). */
  public void clear() { stop(); waiting.clear(); }

  /** One look at the queue: a backlog applied at once, else the next step if the board has shown the last. */
  public void tick() {
    if (waiting.isEmpty()) { stop(); return; }
    if (waiting.size() > backlog) { flush(); return; }
    if (busy() && now.getAsLong() - headSince < maxWaitMs) return;
    S s = waiting.poll(); headSince = now.getAsLong();
    try { applyNow(s); }
    finally { if (waiting.isEmpty()) stop(); }
  }
  /** How long the next step has waited (ms), 0 when none waits. */
  public long headWaited() { return waiting.isEmpty() ? 0 : now.getAsLong() - headSince; }

  private boolean busy() { return gate.showing() || now.getAsLong() - last < gapMs; }
  private void applyNow(S s) { last = now.getAsLong(); apply.accept(s); onApplied.run(); }
  private void start() {
    if (!useTimer) return;
    if (timer == null) timer = new javax.swing.Timer(60, e -> tick());
    if (!timer.isRunning()) timer.start();
  }
  private void stop() { if (timer != null) timer.stop(); }
}
