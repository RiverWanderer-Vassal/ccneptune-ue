package ccue.engine;

import java.util.Random;

/**
 * Dice for a lesson (from CCN UE's {@code LessonGame.Dice}, 0.1.142; standards: "Lesson tries roll fresh dice"): a
 * {@link Random} that follows one seed and switches to another at a set point. A tutorial's scripted steps keep the
 * lesson's seed, so they always go as written; each "try it yourself" switches to a seed of its own when it is begun,
 * and back to that same seed when the try is rebuilt.
 */
public final class LessonDice extends Random {
  private Random now;
  public LessonDice(long seed) { now = new Random(seed); }
  /** From here on, the numbers of this seed. */
  public void switchTo(long seed) { now = new Random(seed); }
  @Override protected int next(int bits) { return now == null ? 0 : now.nextInt() >>> (32 - bits); }   // null only inside Random's own constructor
}
