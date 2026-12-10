package ccue.ai;

import ccue.engine.Side;
import java.util.Random;

/**
 * A game as the AI framework sees it ({@code docs/ai-opponent.md}). {@code G} is the game's own Game class, {@code A} its
 * Action. Each game supplies one adapter; nothing here knows a rule.
 *
 * <p>Every UE engine already has what this asks for: a decision in hand with a side, an apply that throws when an
 * answer is refused, a history (the actions so far), a turn counter, and a {@code RandomPlayer} answering every kind.
 */
public interface Rules<G, A> {
  /** The side that must answer the decision in hand, or null when nothing waits. */
  Side toAct(G g);
  /** The game is over. */
  boolean over(G g);
  /** The winner of a finished game, or null (no winner). */
  Side winner(G g);
  /** The game's turn counter (the look-ahead's horizon is counted in it). */
  int turn(G g);
  /** Actions applied so far (with {@link #decisionKey}, tells a refused answer from a new question). */
  int historySize(G g);
  /** The decision in hand as text, the same for the same question (the game's {@code String.valueOf(decision)}). */
  String decisionKey(G g);
  /** A short name for the kind of decision (tallies of random fallbacks), e.g. "MOVE" or "RESPOND prompt.x". */
  String decisionKind(G g);
  /** Applies an action; throws a RuntimeException when the engine refuses it. */
  void apply(G g, A a);
  /** A uniformly random legal answer (the game's RandomPlayer). */
  A random(G g, Random r);
  /** A finished game replays to the same log from its scenario and history (the harness checks every game). */
  default boolean replaysIdentically(G g) { return true; }
}
