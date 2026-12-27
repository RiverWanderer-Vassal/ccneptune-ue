package ccue.engine;

import java.util.*;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

/**
 * Undo and Redo as every UE game has them (docs/standards.md, "Undo and Redo", Mark, 13 Nov 2026; CCN #332). Nothing
 * here is any game's rules: the game says, for each step of its record, whether it revealed hidden information and
 * whose decision it answered.
 *
 * <p><b>The limit.</b> Undo goes back one step at a time, only over your own steps, until a step that revealed hidden
 * information to the opposing side's disadvantage (it rolled dice or drew cards) or a step that answered the
 * opponent's decision (their reply is a reveal). The limit is the step after it. It is worked out from the record as
 * it now stands, so if the opponent undoes back to your step you may undo on. Solo and hot-seat: no limit (back to just
 * after the start). Against the computer: the same limit as against a person.
 *
 * <p><b>Redo</b> puts back the next undone step, with its recorded results, within the current game; any new action
 * clears it. It is not kept in a save. An undo is never logged.
 */
public final class Undo {
  private Undo() { }

  /**
   * How far back the record may be undone: the smallest record length allowed (at least 1, the start).
   * @param size     the record's length (step 0 is the start)
   * @param revealed whether step i rolled dice, drew cards or otherwise revealed hidden information
   * @param sideOf   the side whose decision step i answered (null for none, e.g. the start or a note)
   * @param me       the player's side, or null for solo and hot-seat (no limit)
   */
  public static <S> int limit(int size, IntPredicate revealed, IntFunction<S> sideOf, S me) {
    if (size <= 1) return Math.max(size, 0);
    if (me == null) return 1;
    int i = size - 1;
    while (i >= 1 && me.equals(sideOf.apply(i)) && !revealed.test(i)) i--;
    return i + 1;
  }
  /** Why Undo can't be used now, as a string key, or null when it can (CCN's undoRefusal; Mark, 19 Nov 2026: the same
   *  rules in every game). "" is nothing to say (no game, nothing played, a log being stepped through);
   *  {@code ui.undo.watching} at a seat that is watching; {@code ui.undo.touchMove} with touch move on;
   *  {@code ui.undo.revealed} when the last step revealed something; {@code ui.undo.ownOnly} when it was the opponent's. */
  public static <S> String refusal(boolean noGame, boolean replaying, boolean watching, boolean touchMove, int size, IntPredicate revealed, IntFunction<S> sideOf, S me) {
    if (noGame || size <= 1 || replaying) return "";
    if (watching) return "ui.undo.watching";
    if (touchMove) return "ui.undo.touchMove";
    if (size > limit(size, revealed, sideOf, me)) return null;
    return revealed.test(size - 1) ? "ui.undo.revealed" : "ui.undo.ownOnly";
  }
  /** As {@link #refusal(boolean, boolean, boolean, boolean, int, IntPredicate, IntFunction, Object)}, and a Manual
   *  correction stays (Mark, 19 Nov 2026, CCA Issus Game 010: "Corrections remain in the manual domain and should not be
   *  undoable"): when the last step is one ({@code fixed}), {@code ui.undo.correction}, in solo and hot-seat too. A
   *  wrong correction is put right by another correction. */
  public static <S> String refusal(boolean noGame, boolean replaying, boolean watching, boolean touchMove, int size, IntPredicate revealed, IntFunction<S> sideOf, S me, IntPredicate fixed) {
    String k = refusal(noGame, replaying, watching, touchMove, size, revealed, sideOf, me);
    if (k != null) return k;
    return fixed != null && size > 1 && fixed.test(size - 1) ? "ui.undo.correction" : null;
  }
  /** May the last step be undone now? */
  public static <S> boolean canUndo(int size, IntPredicate revealed, IntFunction<S> sideOf, S me) {
    return size > limit(size, revealed, sideOf, me);
  }

  /**
   * The steps undone in the current game, for Redo: the most recently undone first. Hold one per game; {@link #clear()}
   * it when a new action is made, a game is loaded or a new game starts.
   */
  public static final class Redo {
    private final Deque<String> undone = new ArrayDeque<>();
    private int at = -1;
    /** The step that was just undone (its encoded action, with its recorded results) from a record of length {@code size}. */
    public void undone(String step, int size) {
      if (at >= 0 && size != at) undone.clear();   // the record moved some other way meanwhile
      undone.push(step); at = size - 1;
    }
    /** Is there a step to put back into a record of this length? */
    public boolean canRedo(int size) { return !undone.isEmpty() && size == at; }
    /** The step to put back (apply it with its recorded results), or null. */
    public String redo(int size) {
      if (!canRedo(size)) return null;
      String s = undone.pop(); at = undone.isEmpty() ? -1 : size + 1; return s;
    }
    /** A new action, a reload or a new game: nothing can be redone. */
    public void clear() { undone.clear(); at = -1; }
    public int size() { return undone.size(); }
  }
}
