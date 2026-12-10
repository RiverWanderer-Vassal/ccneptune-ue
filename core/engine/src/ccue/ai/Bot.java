package ccue.ai;

import java.util.Random;
import java.util.function.BiFunction;

/**
 * The bot contract: the answer to the decision in hand, and why. A bot sees the game but must act only on what its
 * seat may see (hidden cards are re-dealt before any look-ahead: {@link Search#sample}).
 *
 * <p>Given the same game and the same Random, a bot gives the same answer, so games with bots replay. Its answers are
 * ordinary actions: they save, sync online and use the dice service like a player's.
 */
public interface Bot<G, A> {
  /** The action for the decision in hand (the side to act is the decision's). */
  A choose(G g, Random r);
  /** The last choice explained in English, or "" when it was a random fallback. */
  String reason();

  /** A bot from a function, explaining every choice with the same words ("" counts as a fallback). */
  static <G, A> Bot<G, A> of(BiFunction<G, Random, A> f, String reason) {
    return new Bot<G, A>() {
      public A choose(G g, Random r) { return f.apply(g, r); }
      public String reason() { return reason; }
    };
  }
  /** The game's random player as a bot (every choice a fallback). */
  static <G, A> Bot<G, A> random(Rules<G, A> rules) { return of(rules::random, ""); }
}
