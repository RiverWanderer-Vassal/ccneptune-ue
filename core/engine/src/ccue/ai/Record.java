package ccue.ai;

import ccue.engine.Side;
import java.util.List;

/** A recorded game as the training tools read it: the game before its first action, the actions, and how to read them. */
public interface Record<G, A> extends Rules<G, A> {
  /** A new game in the state before the first recorded action. */
  G fresh();
  /** The recorded actions, in order (comments included). */
  List<A> actions();
  /** The action's text without its randomness (the game's {@code Action.core()}): what a choice is compared by. */
  String encode(A a);
  /** The comment this action carries, or null when it is an ordinary action. */
  Coaching.Note note(A a);
  /** The side the computer played, or null (no computer opponent). */
  Side computerSide();
  /** Fixed for the game: seeds the computer's Random ({@link Coaching#botRandom}). */
  String gameKey();
}
