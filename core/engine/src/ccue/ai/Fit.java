package ccue.ai;

import ccue.engine.Side;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Fits a position score to who went on to win (docs/ai-opponent.md, "Direction", point 2). Positions are taken at the
 * start of each turn, from both sides' view, labelled 1 if that side went on to win, 0 if it lost and 0.5 for a game
 * with no winner. The weights come from a regularised logistic regression, so the score reads as a win chance
 * ({@link Model#win}). Games, not positions, are held out for checking: positions of one game are alike.
 *
 * <p>Sources: self-play ({@link #selfPlay}) or a game's own reader of tournament and league logs, which adds rows with
 * {@link Data#add}. The fitted model is plain text ({@link Model#toText}), kept in the game's repo and read by its bot.
 */
public final class Fit {
  private Fit() {}

  /** One position: its features, the result for the side whose view it is, and the game it came from. */
  public static final class Row {
    public final double[] x; public final double y; public final String game;
    public Row(double[] x, double y, String game) { this.x = x; this.y = y; this.game = game; }
  }

  /** The rows gathered so far, with the feature names. */
  public static final class Data {
    public final List<String> names; public final List<Row> rows = new ArrayList<>();
    public Data(List<String> names) { this.names = new ArrayList<>(names); }
    public void add(double[] x, double y, String game) {
      if (x.length != names.size()) throw new IllegalArgumentException("expected " + names.size() + " features, got " + x.length);
      rows.add(new Row(x.clone(), y, game));
    }
    /** Splits by game: about {@code share} of the games (chosen by their name's hash, so the split is stable) are held out. */
    public Data[] split(double share) {
      Data train = new Data(names), test = new Data(names);
      for (Row r : rows) ((Math.floorMod(r.game.hashCode() * 0x9E3779B1, 1000) < share * 1000) ? test : train).rows.add(r);
      return new Data[] { train, test };
    }
    public int games() { Set<String> s = new HashSet<>(); for (Row r : rows) s.add(r.game); return s.size(); }
  }

  /** A fitted score: a weight per feature and an intercept; {@link #win} is the chance that side wins. */
  public static final class Model {
    public final List<String> names; public final double[] w; public final double b;
    public Model(List<String> names, double[] w, double b) { this.names = new ArrayList<>(names); this.w = w.clone(); this.b = b; }
    public double logit(double[] x) { double t = b; for (int i = 0; i < w.length; i++) t += w[i] * x[i]; return t; }
    public double win(double[] x) { return 1 / (1 + Math.exp(-logit(x))); }
    public double weight(String name) { int i = names.indexOf(name); return i < 0 ? 0 : w[i]; }
    /** Lines {@code name = weight}, the intercept as {@code (intercept)}; comments start with #. */
    public String toText() {
      StringBuilder s = new StringBuilder();
      s.append(String.format(Locale.ROOT, "(intercept) = %.6f%n", b));
      for (int i = 0; i < w.length; i++) s.append(String.format(Locale.ROOT, "%s = %.6f%n", names.get(i), w[i]));
      return s.toString();
    }
    public static Model parse(String text) {
      List<String> n = new ArrayList<>(); List<Double> v = new ArrayList<>(); double b = 0;
      for (String line : text.split("\\R")) {
        line = line.trim(); if (line.isEmpty() || line.startsWith("#")) continue;
        int eq = line.lastIndexOf('='); String k = line.substring(0, eq).trim(); double x = Double.parseDouble(line.substring(eq + 1).trim());
        if (k.equals("(intercept)")) b = x; else { n.add(k); v.add(x); }
      }
      double[] w = new double[v.size()]; for (int i = 0; i < w.length; i++) w[i] = v.get(i);
      return new Model(n, w, b);
    }
  }

  /** How well a model predicts: mean log loss (0.693 is a coin), and the share of decided positions called right. */
  public static final class Check {
    public final int rows, games; public final double logLoss, accuracy;
    Check(int rows, int games, double logLoss, double accuracy) { this.rows = rows; this.games = games; this.logLoss = logLoss; this.accuracy = accuracy; }
    public String toString() { return String.format(Locale.ROOT, "%d positions from %d games: log loss %.3f (coin 0.693), called right %.0f%%", rows, games, logLoss, 100 * accuracy); }
  }
  public static Check check(Model m, Data d) {
    double ll = 0; int right = 0, decided = 0;
    for (Row r : d.rows) {
      double p = Math.min(1 - 1e-9, Math.max(1e-9, m.win(r.x)));
      ll -= r.y * Math.log(p) + (1 - r.y) * Math.log(1 - p);
      if (r.y != 0.5) { decided++; if ((p > 0.5) == (r.y > 0.5)) right++; }
    }
    return new Check(d.rows.size(), d.games(), d.rows.isEmpty() ? 0 : ll / d.rows.size(), decided == 0 ? 0 : (double) right / decided);
  }

  /**
   * Logistic regression with an L2 penalty ({@code l2} per feature, on standardised features; the intercept is not
   * penalised), by Newton's method. A few dozen features and some thousands of rows fit in well under a second.
   */
  public static Model logistic(Data d, double l2) {
    int k = d.names.size(), n = d.rows.size();
    if (n == 0) return new Model(d.names, new double[k], 0);
    double[] mu = new double[k], sd = new double[k];
    for (Row r : d.rows) for (int j = 0; j < k; j++) mu[j] += r.x[j] / n;
    for (Row r : d.rows) for (int j = 0; j < k; j++) sd[j] += (r.x[j] - mu[j]) * (r.x[j] - mu[j]) / n;
    for (int j = 0; j < k; j++) sd[j] = sd[j] < 1e-12 ? 1 : Math.sqrt(sd[j]);
    double[] beta = new double[k + 1];   // standardised weights, then the intercept
    for (int it = 0; it < 50; it++) {
      double[] grad = new double[k + 1]; double[][] h = new double[k + 1][k + 1];
      for (Row r : d.rows) {
        double[] z = new double[k + 1]; for (int j = 0; j < k; j++) z[j] = (r.x[j] - mu[j]) / sd[j]; z[k] = 1;
        double t = 0; for (int j = 0; j <= k; j++) t += beta[j] * z[j];
        double p = 1 / (1 + Math.exp(-t)), wgt = p * (1 - p);
        for (int a = 0; a <= k; a++) { grad[a] += (p - r.y) * z[a]; for (int c = 0; c <= k; c++) h[a][c] += wgt * z[a] * z[c]; }
      }
      for (int j = 0; j < k; j++) { grad[j] += l2 * beta[j]; h[j][j] += l2; }
      h[k][k] += 1e-9;
      double[] step = solve(h, grad); double max = 0;
      for (int j = 0; j <= k; j++) { beta[j] -= step[j]; max = Math.max(max, Math.abs(step[j])); }
      if (max < 1e-8) break;
    }
    double[] w = new double[k]; double b = beta[k];
    for (int j = 0; j < k; j++) { w[j] = beta[j] / sd[j]; b -= w[j] * mu[j]; }
    return new Model(d.names, w, b);
  }
  static double[] solve(double[][] a0, double[] b0) {
    int n = b0.length; double[][] a = new double[n][]; for (int i = 0; i < n; i++) a[i] = a0[i].clone(); double[] b = b0.clone();
    for (int c = 0; c < n; c++) {
      int p = c; for (int r = c + 1; r < n; r++) if (Math.abs(a[r][c]) > Math.abs(a[p][c])) p = r;
      double[] t = a[c]; a[c] = a[p]; a[p] = t; double tb = b[c]; b[c] = b[p]; b[p] = tb;
      if (Math.abs(a[c][c]) < 1e-12) continue;
      for (int r = c + 1; r < n; r++) { double f = a[r][c] / a[c][c]; if (f == 0) continue; for (int q = c; q < n; q++) a[r][q] -= f * a[c][q]; b[r] -= f * b[c]; }
    }
    double[] x = new double[n];
    for (int r = n - 1; r >= 0; r--) { if (Math.abs(a[r][r]) < 1e-12) continue; double s = b[r]; for (int q = r + 1; q < n; q++) s -= a[r][q] * x[q]; x[r] = s / a[r][r]; }
    return x;
  }

  /**
   * Self-play: {@code games} games (game i from {@code fresh}), each side's bot from {@code bots}, positions taken at the
   * start of each turn from both sides' view. Games that do not end are left out (no label).
   */
  public static <G, A> Data selfPlay(Rules<G, A> rules, IntFunction<G> fresh, java.util.function.Function<Side, Bot<G, A>> bots,
                                     Features<G> f, int games, long seed, int maxSteps) {
    Data d = new Data(f.names());
    for (int i = 0; i < games; i++) {
      G g = fresh.apply(i);
      Map<Side, Bot<G, A>> seats = new EnumMap<>(Side.class); Map<Side, Random> rand = new EnumMap<>(Side.class);
      for (Side s : Side.values()) { seats.put(s, bots.apply(s)); rand.put(s, new Random(seed * 1_000_003L + i * 31L + s.ordinal())); }
      List<double[]>[] seen = new List[] { new ArrayList<>(), new ArrayList<>() }; int[] lastTurn = { -1 };
      Match.Outcome o = Match.play(rules, g, seats, rand, maxSteps, EnumSet.noneOf(Side.class), (gg, s, a, why) -> {
        int t = rules.turn(gg); if (t == lastTurn[0]) return; lastTurn[0] = t;
        for (Side v : Side.values()) seen[v.ordinal()].add(f.of(gg, v));
      });
      if (!o.over) continue;
      for (Side v : Side.values()) {
        double y = o.winner == null ? 0.5 : o.winner == v ? 1 : 0;
        for (double[] x : seen[v.ordinal()]) d.add(x, y, "self-" + seed + "-" + i);
      }
    }
    return d;
  }
}
