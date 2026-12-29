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
   * The old rule (ignore every flag it may), kept for games started before Mark settled the rule on 29 Dec 2026; new
   * games use {@link #fewest}. How many flags the unit ignores by itself, or {@link #ASK}.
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

  /**
   * THE rule (Mark, 29 Dec 2026: "it must ignore as many as needed to avoid losing blocks. Once that requirement is
   * meet, the unit must take a retreat path the avoids blocking terrain for as long a path as possible. beyond that, any
   * ignoring is voluntary"; then "only the specific methods (support, leader, unit, terrain) of ignoring flags are
   * mandatory. iron will etc are voluntary always", and "once it reaches a choice between equal outcomes, the player is
   * given the decision": lost[] counts only those free ignores, and the game asks for the end hex when the best are
   * equal; from CCA UE 0.1.327): the fewest flags that lose no more blocks than ignoring all it may, so the unit
   * still retreats as far as is free. lost[k]: the blocks the unit loses if it ignores k flags (k = 0 .. all it may ignore
   * for free), worked out by the game (CCA plays each answer out on a copy). Returns that k, 0 when there is nothing to
   * ignore, or {@link #ASK} when the player should choose (a card could change it, a classic log answers, or ignoring
   * saves nothing: a full retreat costs no more, so retreating or holding is their choice).
   * lost[k] must count a route that stops on a lone friendly Leader as losing nothing: the retreat ends there (Mark, 29 Dec
   * 2026: "it is one final way of preventing loss of blocks"), even short of the full distance.
   */
  public static int fewest(int[] lost, boolean cardCouldChange, boolean classicLog) {
    if (lost == null || lost.length <= 1) return 0;
    if (classicLog || cardCouldChange) return ASK;
    int min = Integer.MAX_VALUE; for (int v : lost) min = Math.min(min, v);
    if (lost[0] == min) return ASK;
    for (int k = 0; k < lost.length; k++) if (lost[k] == min) return k;
    return ASK;
  }

  /**
   * After the automatic flags (k, from {@link #fewest}), is the player still asked? Yes when the unit could ignore more
   * (more free flags than k, or something it may spend such as Iron Will): that is voluntary (Mark, 29 Dec 2026: "beyond
   * that, any ignoring is voluntary"), so the question is shown with k as the least, on the usual retreat hexes and ignore
   * icons; no when nothing more can be ignored. Core v0.153.0.
   * @param k the flags ignored automatically
   * @param mayIgnore every flag it could ignore now, free and spent together (no more than the flags rolled)
   */
  public static boolean askForMore(int k, int mayIgnore) { return mayIgnore > k; }
}
