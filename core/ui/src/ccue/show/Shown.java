package ccue.show;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * One "shown" signal in place of polling a board's busy flag on many timers (review "Cause before effect", 14 Dec 2026:
 * fifteen callers each with its own grace period). {@code whenShown(step, action)} runs the action once the game has
 * applied at least {@code step} steps and the board has shown them; prompt buttons, the battle log, banner flashes,
 * sounds, the computer player, automatic retreats, the game-over window, the players' clocks and the hand-over cover
 * subscribe to it. Actions run in the order they were asked for, on the event thread.
 *
 * <p>The game supplies its step count ({@code applied}: the history's size) and whether the board is still showing
 * ({@code showing}, the same gate as its {@link StepQueue}). Nothing waits for ever: after {@code maxWaitMs} an action
 * runs anyway (a safety net, as the old 9 s holds). A load, an undo or a jump ({@link #jump()}) runs every waiting
 * action whose step has been reached and drops those beyond it.
 */
public final class Shown {
  private static final class Wait { final int step; final long since; final Runnable r; Wait(int step, long since, Runnable r) { this.step = step; this.since = since; this.r = r; } }
  private final List<Wait> waits = new ArrayList<>();
  private final IntSupplier applied;
  private final BooleanSupplier showing;
  private final LongSupplier now;
  private final long maxWaitMs;
  private javax.swing.Timer timer;
  private boolean useTimer = true;

  public Shown(IntSupplier applied, BooleanSupplier showing, long maxWaitMs) { this(applied, showing, maxWaitMs, Clock::now); }
  public Shown(IntSupplier applied, BooleanSupplier showing, long maxWaitMs, LongSupplier now) {
    this.applied = applied; this.showing = showing; this.maxWaitMs = maxWaitMs; this.now = now;
  }
  /** No Swing timer: the owner calls {@link #poll()} (tests, films). */
  public Shown manual() { useTimer = false; return this; }

  /** Whether step {@code step} has been applied and shown. */
  public boolean shown(int step) { return applied.getAsInt() >= step && !showing.getAsBoolean(); }
  /** Runs {@code r} once step {@code step} has been shown: at once if it has (and nothing asked earlier still waits). */
  public void whenShown(int step, Runnable r) {
    if (waits.isEmpty() && shown(step)) { r.run(); return; }
    waits.add(new Wait(step, now.getAsLong(), r));
    start();
  }
  /** Runs {@code r} once everything applied so far has been shown. */
  public void whenIdle(Runnable r) { whenShown(applied.getAsInt(), r); }
  /** Something waits for a step to be shown. */
  public boolean waiting() { return !waits.isEmpty(); }

  /** Runs, in order, every action whose step has been shown (or has waited too long); stops at the first still waiting. */
  public void poll() {
    while (!waits.isEmpty()) {
      Wait w = waits.get(0);
      if (!shown(w.step) && now.getAsLong() - w.since < maxWaitMs) break;
      waits.remove(0);
      w.r.run();
    }
    if (waits.isEmpty()) stop();
  }
  /**
   * A load, an undo or a jump: what has been reached runs now; what lay beyond the game as it now stands (an undo took
   * the step back) can no longer be shown and is dropped. Returns how many were dropped, so a caller that must know
   * (a prompt waiting on a step taken back) can rebuild what it showed.
   */
  public int jump() {
    int n = applied.getAsInt();
    List<Wait> run = new ArrayList<>();
    for (Wait w : waits) if (w.step <= n) run.add(w);
    int dropped = waits.size() - run.size();
    waits.clear(); stop();
    for (Wait w : run) w.r.run();
    return dropped;
  }
  /** The board's busy flag as this signal sees it, for a host that still asks one (core's ComputerSeat.Host.busy,
   *  HandOver.Host.busy): busy until everything applied has been shown. One signal, not a second timer of its own. */
  public java.util.function.BooleanSupplier busy() { return () -> !shown(applied.getAsInt()); }

  private void start() {
    if (!useTimer) return;
    if (timer == null) timer = new javax.swing.Timer(50, e -> poll());
    if (!timer.isRunning()) timer.start();
  }
  private void stop() { if (timer != null) timer.stop(); }
}
