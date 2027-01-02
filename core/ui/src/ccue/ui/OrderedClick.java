// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A single click on a unit (or Leader) that already has its order, while its side is still ordering (core standard
 * "Clicks"; Mark, 2 Jan 2027, all five games, from Ancients' Akragas game bf98a6, where one click on an ordered unit with
 * an order still unused silently took that order back). The click picks the piece up for movement: ordering ends, however
 * many orders are left, and the piece is selected in the movement phase, as it already was once every order had been
 * given. A click never takes an order back: that is right-click "Take back this order", or Back. Back can undo the early
 * end of ordering, so a stray click never costs the player the orders left: the pick-up goes ahead only when ending the
 * ordering rolls no dice and draws or shows no card (Back stops at those), and only when the piece can be moved next.
 * Otherwise the click leaves the orders as they are, and the game says so (and how to take an order back).
 * The game gives the actions that end the ordering (its "Done ordering") and a copy of the game to try them on.
 */
public final class OrderedClick {
  private OrderedClick() { }

  /** What the click does. */
  public enum Verdict {
    /** Apply the actions, then select the piece in the movement phase; tell the player how many orders were left unused
     *  and that Back gives them back. */
    PICK_UP,
    /** Leave the orders as they are: the piece could not be moved next, or ending the ordering could not be taken back.
     *  Tell the player that the unit has its order (right-click or Back takes it back; Done ordering ends the ordering). */
    STAY
  }

  /**
   * @param endOrders   the actions that end the ordering, in order (the game's "Done ordering")
   * @param copy        a fresh copy of the game, or null when none can be made (STAY)
   * @param movesNext   on the copy after them: can this piece be moved there (is it offered in the movement phase)?
   */
  public static <A, T extends DoubleClick.Trial<A>> Verdict judge(List<A> endOrders, Supplier<T> copy, Predicate<T> movesNext) {
    if (endOrders == null || endOrders.isEmpty() || copy == null) return Verdict.STAY;
    T t;
    try { t = copy.get(); } catch (RuntimeException ex) { return Verdict.STAY; }
    if (t == null) return Verdict.STAY;
    try {
      for (A a : endOrders) { t.apply(a); if (t.lastRevealed()) return Verdict.STAY; }   // Back could not give the orders back
    } catch (RuntimeException ex) { return Verdict.STAY; }
    return movesNext.test(t) ? Verdict.PICK_UP : Verdict.STAY;
  }

  /** The orders left unused when the click ended the ordering (for the game's note: "2 orders left unused: Back gives
   *  them back"); never below 0. */
  public static int unused(int mayOrder, int ordered) { return Math.max(0, mayOrder - ordered); }
}
