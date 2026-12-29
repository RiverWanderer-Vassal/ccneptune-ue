package ccue.ui;

import java.util.Objects;

/**
 * Dice already seen are not shown again after an undo or a resync (core standard; CCN UE, Mark, P406 Halle v
 * toganalper, 4 Dec 2026 [t5.5.140]: "keep re-displaying dice when they were dismissed"; and 15 Nov 2026: "dice still
 * hang around ... even reappeared"; for every module from the 29 Dec 2026 review). The board keeps how many rolls it
 * has shown and of which game. When the game is rebuilt (the table's copy, a resync, the other player's undo of a step
 * with no dice) with the same first action and the same number of rolls, it is the same table: the tray goes on as it
 * was ({@link #sameTable}). Otherwise {@link #decide} says whether to start afresh (another game, an undo past dice, a
 * jump, or many rolls at once: the last roll shows still and goes once its battle is over) or to throw the new rolls.
 */
public final class DiceSeen {
  private DiceSeen() {}
  /** Nothing to do: no new dice. */
  public static final int NONE = 0;
  /** Start afresh: show only the last roll, still. */
  public static final int RESET = 1;
  /** Throw the rolls after those already seen. */
  public static final int NEW = 2;
  /** At most this many rolls at once are thrown; more is a jump. */
  public static final int MAX_NEW = 6;

  /** The rebuilt game is the same table: same first action, and no roll added or taken away. */
  public static boolean sameTable(Object shownFirstAction, Object nowFirstAction, int seen, int now) {
    return seen == now && Objects.equals(shownFirstAction, nowFirstAction);
  }
  /**
   * What to do with the dice: sameGame (the game shown, or {@link #sameTable}), seen (rolls shown, -1 for none yet), now
   * (rolls in the game), jump (the history moved other than by a step of play).
   */
  public static int decide(boolean sameGame, int seen, int now, boolean jump) {
    if (!sameGame || seen < 0 || now < seen || now - seen > MAX_NEW || jump && now != seen) return RESET;
    return now > seen ? NEW : NONE;
  }
}
