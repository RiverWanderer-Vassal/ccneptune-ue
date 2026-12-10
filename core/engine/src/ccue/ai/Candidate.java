package ccue.ai;

/** One answer the look-ahead weighs: the action, its explanation, the game's prior score and the search's score. */
public final class Candidate<A> {
  public final A action; public final String why;
  /** The game's own quick judgement (used to pick which candidates to offer; the search does not read it). */
  public double prior;
  /** The search's score: the mean position score of its rollouts. */
  public double score;
  public Candidate(A action, String why, double prior) { this.action = action; this.why = why; this.prior = prior; }
  @Override public String toString() { return why + " (" + score + ")"; }
}
