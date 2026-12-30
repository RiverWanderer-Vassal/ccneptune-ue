package ccue.results;

/**
 * How lucky a side's dice were, as a share of games, and the chance of one attack (core, Mark 30 Dec 2026: "For luck, is
 * it possible to say Luck better than x% of games ?", then "give that stat its own line"; and for the lead-in "was it a
 * lucky potshot or an overwhelming attack?").
 *
 * Worked out exactly from the dice actually thrown: each die's chance of a hit (its hit faces over its faces, as the game
 * decided for that roll: {@link RollInfo#chance}) gives the whole spread of hit totals those same throws could have made
 * (a Poisson-binomial distribution). No other games are needed, and nothing is fetched.
 */
public final class LuckShare {
  private LuckShare() {}

  /** The spread of hit totals for dice with these hit chances: d[k] = chance of exactly k hits. */
  public static double[] spread(double[] chances) {
    double[] d = new double[chances.length + 1];
    d[0] = 1;
    int n = 0;
    for (double p : chances) {
      if (Double.isNaN(p)) continue;
      double q = Math.max(0, Math.min(1, p));
      n++;
      for (int k = n; k >= 1; k--) d[k] = d[k] * (1 - q) + d[k - 1] * q;
      d[0] *= 1 - q;
    }
    return d;
  }

  /**
   * "Luck better than this share of games", 0 to 100: the chance that the same throws score fewer hits than were rolled,
   * a tie counted half (so average luck reads 50). -1 with no dice.
   */
  public static int betterThan(double[] chances, double hits) {
    if (chances == null || chances.length == 0) return -1;
    double[] d = spread(chances);
    int h = (int) Math.round(hits);
    double below = 0, at = 0;
    for (int k = 0; k < d.length; k++) { if (k < h) below += d[k]; else if (k == h) at = d[k]; }
    return (int) Math.round(100 * (below + at / 2));
  }

  /** The chance that dice with these hit chances score at least {@code need} hits (one attack: "one chance in 3"). */
  public static double atLeast(double[] chances, int need) {
    if (need <= 0) return 1;
    double[] d = spread(chances);
    double s = 0;
    for (int k = need; k < d.length; k++) s += d[k];
    return Math.min(1, s);
  }

  /** A chance as "one in N": {N, exact?}. Exact when 1/chance is a whole number (a single die: one in 3, one in 6). */
  public static int[] oneIn(double chance) {
    if (chance <= 0) return new int[] { 0, 0 };
    double r = 1 / chance;
    int n = (int) Math.max(1, Math.round(r));
    return new int[] { n, Math.abs(r - n) < 0.01 ? 1 : 0 };
  }
}
