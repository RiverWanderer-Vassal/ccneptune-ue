package ccue.engine;

/**
 * Flags ignored without asking (core standard "Flags a blocked retreat would cost are ignored by themselves"; Mark,
 * 29 Dec 2026, on Medieval: "CCN's auto-ignore blocked retreat where possible is also not implemented in CCM"). From CCN
 * UE's {@code Combat} (AUTO_IGNORE 0.1.39, BLOCKED_IGNORE and SHORT_IGNORE 0.1.17x: Mark, 3 and 16 Nov 2026, Friedland:
 * "a forced retreat that causes hits MUST ignore as many flags as possible before hits are applied. That can be
 * automatic"). The game works out the facts (its own rules: which flags may be ignored for free, what the retreat costs);
 * this decides. Core v0.132.0.
 */
public final class FlagIgnore {
  private FlagIgnore() { }
  /** Ask the player. */
  public static final int ASK = -1;
  /**
   * How many flags the unit ignores by itself, or {@link #ASK}.
   * @param flags the flags rolled against it
   * @param free how many of them it may ignore for free (terrain, Leader, unit type; never a counter or card it would spend)
   * @param retreatCostsBlock retreating the full flags would cost it a block (no room at all, or not room enough)
   * @param cardCouldChange a card or counter could still change the answer for its owner (CCN: Hold the Line Leader), or
   *        the other side could think so: skipping the question would show the hand
   * @param classicLog the game is steered by a classic log (its player chose; the log answers the question)
   */
  public static int auto(int flags, int free, boolean retreatCostsBlock, boolean cardCouldChange, boolean classicLog) {
    int m = Math.min(Math.max(0, free), Math.max(0, flags));
    if (m == 0) return 0;                        // nothing it may ignore: no question
    if (classicLog || cardCouldChange) return ASK;
    if (retreatCostsBlock) return m;              // every flag it may: always best, and no choice worth asking
    return ASK;                                   // a full retreat is free: retreating or holding is the player's choice
  }
}
