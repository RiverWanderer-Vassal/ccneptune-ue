package ccue.film;

/** How lucky a roll was: the chance of doing at least as well (or as badly) with the same dice. A film calls out a roll
 *  that took two or more at a 1 in 12 chance or less (CCA's films' lucky roll; CCN's "A lucky roll!", Mark 2 Dec 2026). */
public final class Luck {
  private Luck() { }
  /** The odds at or under which a roll is called lucky (or unlucky). */
  public static final double CALL_AT = 1 / 12.0;
  public static double binom(int n, int k) { double r = 1; for (int i = 1; i <= k; i++) r = r * (n - k + i) / i; return r; }
  /** The chance of {@code k} or more successes in {@code n} dice, each scoring with chance {@code p}. */
  public static double atLeast(int n, int k, double p) {
    double s = 0; for (int j = Math.max(0, k); j <= n; j++) s += binom(n, j) * Math.pow(p, j) * Math.pow(1 - p, n - j); return s;
  }
  /** The chance of {@code k} or fewer. */
  public static double atMost(int n, int k, double p) {
    double s = 0; for (int j = 0; j <= Math.min(n, k); j++) s += binom(n, j) * Math.pow(p, j) * Math.pow(1 - p, n - j); return s;
  }
  /** The roll is worth calling out as lucky: two or more taken, at {@link #CALL_AT} or less. */
  public static boolean lucky(int n, int took, double p) { return took >= 2 && n >= took && p > 0 && p < 1 && atLeast(n, took, p) <= CALL_AT; }
}
