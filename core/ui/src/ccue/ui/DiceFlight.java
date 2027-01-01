// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

/**
 * Whether a throw's dice are still in the air, worked out from the throw's own times rather than from the dice being
 * painted (core v0.245.0). A flag set while the dice are painted goes stale when they stop being painted: light graphics
 * switched on in mid-throw (dice thrown onto the battlefield turned off), dice clicked away, a window hidden. In Ancients
 * that kept "dice in the air" true, so every choice after dice waited its full hold (Mark, 1 Jan 2027: slow combat and
 * retreats against Varrobot). Napoleonics' {@code diceUntil()} works this way already. One per board.
 */
public final class DiceFlight {
  /** The clock (ms); tests replace it. */
  java.util.function.LongSupplier clock = System::currentTimeMillis;
  private volatile long until;

  /** A throw starts now and its dice land after {@code flightMs} (the game's own throw length). */
  public void thrown(long flightMs) { until = clock.getAsLong() + Math.max(0, flightMs); }
  /** The dice have landed, or are no longer shown (cleared, clicked away, light graphics): not in the air from now. */
  public void landed() { until = 0; }
  /** Are the dice in the air now? Runs out by itself at the landing time, whether or not the dice were painted. */
  public boolean inAir() { return clock.getAsLong() < until; }
  /** Stops the game's dice repaint timer once the dice are down: call from that timer's own tick, so the timer ends even
   *  when the dice are no longer painted. True when it was stopped. */
  public boolean stopWhenDown(javax.swing.Timer t) {
    if (t == null || inAir() || !t.isRunning()) return false;
    t.stop(); return true;
  }
}
