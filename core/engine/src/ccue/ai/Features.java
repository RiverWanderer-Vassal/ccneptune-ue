package ccue.ai;

import ccue.engine.Side;
import java.util.List;

/**
 * The features of a position from one side's view, which a fitted position score weighs (docs/ai-opponent.md,
 * "Direction", point 2). Each game supplies its own (CCN: banners, blocks, fragile units, threats, objectives, hand...);
 * core fits the weights ({@link Fit}). A feature should read "good for {@code me}" when positive and be the mirror of
 * the other side's: of(g, me) = -of(g, me.other()) where the game allows, so one set of weights serves both sides.
 */
public interface Features<G> {
  /** The names, in the order {@link #of} returns them; they key the fitted weights. */
  List<String> names();
  /** The features of the position for {@code me}, using only what {@code me} may see. */
  double[] of(G g, Side me);
}
