// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;

/**
 * Back and Reset (cc-ue-core docs/standards.md, "Back and Reset"; Mark, 3 Dec 2026: "Back should go back one action.
 * Reset goes back to the last checkpoint or start of current / previous (if just transitioned) phase"). Back is the
 * game's Undo (one step). Reset takes back the steps of the phase now running, or, when nothing has been done in it yet,
 * the steps of the phase before it; never past a step that rolled dice, drew cards or was a Manual correction, and
 * never past what Undo itself refuses (the opponent's answer online). Game-neutral: the game gives each step's phase
 * key (its turn and phase), so this can move to core (docs/seeding.md candidate) unchanged. CCN 0.1.312 built it first.
 */
public final class PhaseReset {
  private PhaseReset() { }

  /** Where the phase now running began: the first of the trailing steps whose key is {@code now} ({@code size} when none). */
  public static int phaseStart(int size, IntFunction<Object> key, Object now) {
    int i = size;
    while (i > 1 && Objects.equals(key.apply(i - 1), now)) i--;
    return i;
  }

  /** Where Reset goes: the current phase's start, or the previous phase's when nothing has been done in this one yet;
   *  never below {@code floor}. Equal to {@code size} when there is nothing to take back. */
  public static int target(int size, IntFunction<Object> key, Object now, int floor) {
    int start = phaseStart(size, key, now);
    if (start >= size && size > 1) {
      Object k = key.apply(size - 1);
      int i = size - 1;
      while (i > 1 && Objects.equals(key.apply(i - 1), k)) i--;
      start = i;
    }
    return Math.min(size, Math.max(start, floor));
  }

  /** Was Reset's target the previous phase (nothing done in this one yet)? */
  public static boolean previous(int size, IntFunction<Object> key, Object now) { return phaseStart(size, key, now) >= size; }

  /** The shortest record Reset may go to: never past the last step that revealed something or was a correction (step 0,
   *  the start, always stays). */
  public static int floor(int size, IntPredicate revealed, IntPredicate fixed) {
    for (int i = size - 1; i >= 1; i--) if (revealed.test(i) || (fixed != null && fixed.test(i))) return i + 1;
    return 1;
  }

  /** Undo, step by step, until the record has {@code target} steps; stops as soon as Undo refuses or a step does not go. */
  public static void undoTo(int target, IntSupplier size, BooleanSupplier canUndo, Runnable undo) {
    for (int guard = 0; guard < 500 && size.getAsInt() > target && canUndo.getAsBoolean(); guard++) {
      int before = size.getAsInt();
      undo.run();
      if (size.getAsInt() >= before) break;
    }
  }
}
