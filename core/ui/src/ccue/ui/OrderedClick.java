// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import javax.swing.Timer;

/**
 * A single click on a unit or Leader that already has its order, while its side is still ordering (core standard "A click
 * on an ordered piece takes its order back, visibly"; Mark, 2 Jan 2027, all games, choosing "Take the order back, visibly"
 * after the ordering review of Ancients' Akragas game bf98a6, where an order went silently; keeps his 13 Nov 2026 rule
 * that a second click takes the order back). Replaces v0.250.0's "a click picks it up".
 * <ul>
 * <li>Orders still to give: the click takes that piece's order back, once the double-click time has passed with no second
 *     click (a double-click ends the ordering instead, core {@link DoubleClick}), and the game says so: "Order taken back
 *     from &lt;piece&gt;." Before the click, the pointer's hint over an ordered piece says "Take back this order".</li>
 * <li>Where the rules keep the order (a Leader's own unit while linked units rely on it; a card that orders it for you and
 *     lets no other take its place), nothing changes and the game says why: never a silent click.</li>
 * <li>Every order given: the click goes on to movement, as before (core row "Clicks move on to the next step").</li>
 * </ul>
 * The game gives the words (its own strings) and does the acting; this class gives the verdict and the wait.
 */
public final class OrderedClick {
  private OrderedClick() { }

  /** How long the take-back waits for a second click: the double-click time. */
  public static final int WAIT_MS = DoubleClick.MS;

  /** What the click does. */
  public enum Verdict {
    /** After {@link #WAIT_MS} with no second click: take the piece's order back, then say "Order taken back from ...". */
    TAKE_BACK,
    /** The rules keep the order: change nothing, and say why. */
    REFUSE,
    /** Every order is given: the click goes on to movement (the game's usual full-orders click). */
    MOVE_ON
  }

  /**
   * @param allGiven     every order the card gives is given (and the game's full-orders click applies)
   * @param mayTakeBack  the rules let this piece's order be taken back now (the game tries it on a copy)
   */
  public static Verdict judge(boolean allGiven, boolean mayTakeBack) {
    if (allGiven) return Verdict.MOVE_ON;
    return mayTakeBack ? Verdict.TAKE_BACK : Verdict.REFUSE;
  }

  /**
   * The wait before a take-back: one at a time. {@link #start} runs the take-back after {@link #WAIT_MS} on Swing's
   * thread; a second click (the double-click) or any other action first calls {@link #cancel}.
   */
  public static final class Pending {
    private Timer timer;
    private int piece = -1;
    /** Wait, then run {@code takeBack} (on Swing's thread) unless cancelled; replaces any wait already running. */
    public void start(int pieceId, Runnable takeBack) {
      cancel();
      piece = pieceId;
      timer = new Timer(WAIT_MS, e -> { Timer t = timer; timer = null; piece = -1; if (t != null) takeBack.run(); });
      timer.setRepeats(false);
      timer.start();
    }
    /** Stop the wait; true if one was running. */
    public boolean cancel() {
      boolean was = timer != null;
      if (timer != null) timer.stop();
      timer = null; piece = -1;
      return was;
    }
    /** The piece waiting to have its order taken back, or -1. */
    public int piece() { return piece; }
    /** True while a take-back waits. */
    public boolean waiting() { return timer != null; }
  }
}
