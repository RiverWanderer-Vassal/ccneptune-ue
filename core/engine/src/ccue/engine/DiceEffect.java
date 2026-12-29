package ccue.engine;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;

/**
 * Which dice of a roll took effect, for the rings round them (core standard "Ring only the dice that took effect"; Mark,
 * Eylau playtest 11 Nov 2026: "don't circle dice that have no effect - e.g. overkills and flags for an eliminated unit.
 * Uncircle flags that get ignored"). Display only: worked out from the game's own record (the roll, and the battle log
 * after it), never from the rules. From CCN and CCA {@code DiceEffect} (the same arithmetic in both), in core v0.125.0.
 *
 * The game reads its own log keys (blocks lost, eliminated, flags ignored) inside the roll's {@link #window} and passes
 * what it found to {@link #settle}.
 */
public final class DiceEffect {
  private DiceEffect() {}

  /**
   * {hits, flags} that took effect.
   * @param hits the hit dice the roll counted (already capped by any rule's count)
   * @param flags the flag dice that could count
   * @param lost blocks the target lost to this roll (from the log), or -1 when no loss line was found
   * @param wiped the loss eliminated the target
   * @param ignored flags the target ignored (from the log)
   * @param logFound the roll's own log line was found
   * @param gone the target has left the battlefield
   * @param blocks the target's blocks now
   */
  public static int[] settle(int hits, int flags, int lost, boolean wiped, int ignored, boolean logFound, boolean gone, int blocks) {
    int effHits;
    if (lost >= 0) effHits = Math.min(hits, lost);
    else if (logFound && !gone) effHits = Math.min(hits, blocks);   // not taken yet (or nothing to take)
    else effHits = gone ? 0 : hits;
    int effFlags = wiped || (gone && lost < 0 && hits > 0) ? 0 : Math.max(0, flags - ignored);
    return new int[] { effHits, effFlags };
  }

  /**
   * The battle log's lines for roll i of n: {its own line, the line of the next roll (or the log's end)}, or null when
   * its line is not found. lineOf(j) tells roll j's own line; searched from the end back (a step's rolls are its last
   * lines), at most lookback lines before the next roll's line.
   */
  public static int[] window(List<Msg> log, int n, int i, IntFunction<Predicate<Msg>> lineOf, int lookback) {
    int end = log.size(), at = -1;
    for (int j = n - 1; j >= i; j--) {
      int m = find(log, lineOf.apply(j), end, lookback);
      if (m < 0) { if (j == i) return null; continue; }   // a roll with no line of its own: the next one's window stays
      if (j == i) { at = m; break; }
      end = m;
    }
    return at < 0 ? null : new int[] { at, end };
  }
  private static int find(List<Msg> log, Predicate<Msg> p, int before, int lookback) {
    for (int k = before - 1; k >= Math.max(0, before - lookback); k--) if (p.test(log.get(k))) return k;
    return -1;
  }

  /** A line that shows these dice (a {@link Msg.Dice} argument with equal faces) and, when piece is 0 or more, names that piece. */
  public static boolean rollLine(Msg m, List<?> faces, int piece) {
    boolean dice = false;
    for (Object a : m.args) if (a instanceof Msg.Dice && ((Msg.Dice) a).faces.equals(faces)) { dice = true; break; }
    if (!dice) return false;
    if (piece < 0) return true;
    for (Object a : m.args) if (pid(a) == piece) return true;
    return false;
  }

  /** A piece reference's id ({@link Msg.P} or a {@link Msg.Ref}), or -1. */
  public static int pid(Object a) { return a instanceof Msg.P ? ((Msg.P) a).id : a instanceof Msg.Ref ? ((Msg.Ref) a).id() : -1; }
}
