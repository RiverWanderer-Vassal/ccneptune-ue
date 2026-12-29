// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.show.StepQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Neptune's steps waiting their turn on the board (cause before effect; Mark, as for CCN UE 14 Dec 2026: "a viewer always sees
 * a cause before its effect"): core's {@link StepQueue} (cc-ue-core v0.96.0) with this board's gate, as CCN UE's
 * ShowSteps. A step from the other player (or a log being stepped through) is applied once the board has taken in the
 * last ({@code caughtUp}, given at most {@link #TAKE_IN_MS} for its next frame) and is no longer showing it
 * ({@code animating}: dice, hits, moves, sounds), {@link #GAP_MS} apart. More than {@link #BACKLOG} are applied at once
 * and shown as they stand; a step never waits more than {@link #MAX_WAIT_MS}. Vassal-free.
 */
public final class ShowSteps {
  private ShowSteps() { }
  public static final int BACKLOG = 24, GAP_MS = 300;
  public static final long MAX_WAIT_MS = 9000;
  static final long TAKE_IN_MS = 1500;

  /** The queue; {@code caughtUp}: the board has taken in the last step applied; {@code animating}: still showing it. */
  public static <S> StepQueue<S> queue(BooleanSupplier caughtUp, BooleanSupplier animating, Consumer<S> apply, LongSupplier now) {
    long[] notTakenSince = { 0 };
    StepQueue.Gate gate = () -> {
      if (!caughtUp.getAsBoolean()) {
        if (notTakenSince[0] == 0) notTakenSince[0] = now.getAsLong();
        return now.getAsLong() - notTakenSince[0] < TAKE_IN_MS;
      }
      notTakenSince[0] = 0;
      return animating.getAsBoolean();
    };
    return new StepQueue<S>(gate, s -> { notTakenSince[0] = 0; apply.accept(s); }, BACKLOG, GAP_MS, now).maxWait(MAX_WAIT_MS);
  }
}
