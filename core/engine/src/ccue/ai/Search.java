package ccue.ai;

import ccue.engine.Side;
import java.util.List;
import java.util.Random;

/**
 * What a game supplies for {@link Lookahead}: which decisions to search, the candidates, a private sample of the
 * position, the rollout policy and the position score. Everything that knows a rule lives here, in the game.
 */
public interface Search<G, A> extends Rules<G, A> {
  /** The decision in hand is one the look-ahead handles (the rest go to the fallback bot). */
  boolean searchable(G g);
  /** The candidate answers to the decision in hand, each with its English explanation. */
  List<Candidate<A>> candidates(G g);
  /**
   * A private copy of the game for one rollout, as {@code me} may see it: the copy rolls from {@code r}, and every card
   * {@code me} cannot see (the other hand, the decks, anything face down) is dealt again from the cards it has not
   * seen. The real game's seeds and deck order are never read: this is the no-peeking rule.
   */
  G sample(G g, Side me, Random r);
  /** The action with a fresh seed for the copy (the candidate was built for the real game). */
  A fresh(A a);
  /** A new rollout policy for one side (usually the game's first-level bot). */
  Bot<G, A> rolloutPolicy(Side side);
  /** The position from {@code me}'s view (the game's own units: a block, a banner...); a finished game scores its result. */
  double eval(G g, Side me);
  /** Called once before rollouts run on more than one thread (warm any shared caches of the engine). */
  default void prepareThreads(G g) {}
}
