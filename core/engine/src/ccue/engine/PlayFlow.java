package ccue.engine;

import java.util.List;
import java.util.Random;

/**
 * Small play-flow rules every UE module follows (from CCN UE; for every module from the 29 Dec 2026 review), kept here
 * so each game asks the same question the same way. The game supplies its own sides, units and windows.
 * <ul>
 * <li><b>Touch move</b> (Mark, 3 Nov 2026; under Competitive game): nothing can be taken back, Command card play
 * included; shown in the log at the start. {@link #undoAllowed}.</li>
 * <li><b>Hand corrections</b> (#167; Mark's answers): More › Hand corrections draws a card or discards one at random,
 * logged, for any hand; in a competitive game online against a person only once the opponent approves; never asked solo
 * or hot-seat. {@link #correction}.</li>
 * <li><b>End turn before the draw</b> (CCN 0.1.476): when a turn's play is over its player presses End turn (draw)
 * before the card is drawn, so Back can still take back the last step; the computer ends its turns at once, and an
 * end-of-turn window that already draws is that press. {@link #askEndTurn}.</li>
 * <li><b>Clicks move on to the next step</b> (Mark, 26 Nov 2026, Austerlitz playtest; display option, on by default):
 * with every order given a click on an ordered unit ends ordering and picks it up; in movement a click on an enemy
 * battles when every ordered unit has moved or is in range, else the units it would cost are outlined and a second
 * click on that enemy goes on anyway. {@link #enemyClick}.</li>
 * <li><b>Random side</b> (Mark, 12 Nov 2026: "taking a random side should be an option"): drawn when the game starts,
 * from the sides still free. {@link #randomSide}.</li>
 * </ul>
 */
public final class PlayFlow {
  private PlayFlow() {}
  /** Touch move: may anything be taken back. */
  public static boolean undoAllowed(boolean touchMove) { return !touchMove; }

  /** A hand correction: made at once, or once the opponent approves. */
  public enum Correction { AT_ONCE, OPPONENT_APPROVES }
  /** Competitive games online against a person ask the opponent; solo, hot-seat and friendly games never do. */
  public static Correction correction(boolean competitive, boolean againstPersonElsewhere) {
    return competitive && againstPersonElsewhere ? Correction.OPPONENT_APPROVES : Correction.AT_ONCE;
  }

  /** End turn before the draw: ask this player to press End turn (draw), unless the computer plays the side or the
   *  end-of-turn window's own "Draw and end turn" is that press. Games saved before the rule (oldGame) go on without. */
  public static boolean askEndTurn(boolean computerSide, boolean endWindowDraws, boolean oldGame) {
    return !computerSide && !endWindowDraws && !oldGame;
  }

  /** Click-through in movement: battle at once. */
  public static final int GO = 0;
  /** Outline the units still to move; a second click on the same enemy battles. */
  public static final int OUTLINE = 1;
  /** A click on an enemy during movement: stillToMove = ordered units that have not moved and could not battle from
   *  where they stand; sameEnemyAgain = this enemy was clicked just before (within the outline's time). */
  public static int enemyClick(int stillToMove, boolean sameEnemyAgain) { return stillToMove == 0 || sameEnemyAgain ? GO : OUTLINE; }

  /** Random side: one of the sides still free, or the observer when none is. */
  public static <S> S randomSide(List<S> free, S observer, Random rng) {
    return free.isEmpty() ? observer : free.get(rng.nextInt(free.size()));
  }
}
