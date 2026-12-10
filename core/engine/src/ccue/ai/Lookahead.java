package ccue.ai;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * The second-level bot: a sampled one-turn look-ahead (first built as CCN's {@code LookaheadBot}, ccnapoleonics-ue #44).
 * At each decision the game marks searchable it takes the game's candidates and plays each out on private copies
 * ({@link Search#sample}) to the end of the turn, the rest of the turn and both sides' reactions played by the
 * game's rollout policy, and answers with the candidate whose positions score best on average. Every other
 * decision is the fallback bot's (the game's first-level bot).
 *
 * <ul>
 * <li>Common seeds: the k-th rollout of every candidate shares one seed, so candidates meet the same dice and the same
 *     deal of the hidden cards; then the {@code fin} best get {@code resample} more batches, so a lucky first batch
 *     does not decide.</li>
 * <li>The search's randomness is one number from the bot's own stream: the same stream gives the same answer (games
 *     replay), on one thread or several.</li>
 * <li>Asked the same question again with nothing applied (the engine refused the answer), or if the search throws,
 *     the fallback bot answers.</li>
 * </ul>
 */
public final class Lookahead<G, A> implements Bot<G, A> {
  /**
   * How much searching: rollouts per candidate, extra batches for the best few, turns beyond its own, threads. With
   * {@code budget} above 0 the rollouts per decision are shared out by successive halving instead ({@link #halve});
   * {@code samples} is then the least any candidate gets in a round, and {@code resample} and {@code fin} are unused.
   */
  public static final class Settings {
    public int samples = 4, resample = 2, fin = 2, reply = 0, threads = 1, maxSteps = 400, budget = 0;
    /** Settings from system properties {@code <prefix>samples, resample, final, reply, threads, budget}, e.g. prefix "ai.la.". */
    public static Settings fromProperties(String prefix) {
      Settings s = new Settings();
      s.samples = get(prefix + "samples", s.samples); s.resample = get(prefix + "resample", s.resample); s.fin = get(prefix + "final", s.fin);
      s.reply = get(prefix + "reply", s.reply); s.threads = get(prefix + "threads", s.threads);
      s.budget = get(prefix + "budget", s.budget);
      return s;
    }
    static int get(String k, int d) { String v = System.getProperty(k); return v == null ? d : (int) Double.parseDouble(v); }
  }

  private final Search<G, A> game; private final Bot<G, A> fallback; private final Settings set;
  private String reason = "", last; private int lastHist = -1; private boolean warmed;
  /** For the harness's report: decisions searched, rollouts played, their steps, rollouts abandoned, time spent. */
  public long searched, rollouts, rolloutSteps, abandoned, nanos;

  public Lookahead(Search<G, A> game, Bot<G, A> fallback, Settings settings) { this.game = game; this.fallback = fallback; this.set = settings; }

  public String reason() { return reason; }

  public A choose(G g, Random r) {
    String key = game.decisionKey(g); int h = game.historySize(g);
    boolean again = key.equals(last) && h == lastHist; last = key; lastHist = h;
    if (again || !game.searchable(g)) return fall(g, r);
    long t0 = System.nanoTime();
    long base = r.nextLong();
    if (set.threads > 1 && !warmed) { game.prepareThreads(g); warmed = true; }
    try {
      List<Candidate<A>> cands = game.candidates(g);
      if (cands.isEmpty()) return fall(g, r);
      if (cands.size() == 1) { reason = cands.get(0).why; return cands.get(0).action; }
      searched++;
      score(g, game.toAct(g), cands, base);
      Candidate<A> best = cands.get(0);
      for (Candidate<A> c : cands) if (c.score > best.score) best = c;
      reason = best.why + String.format(Locale.ROOT, " [look-ahead %.1f, next %.1f]", best.score, runnerUp(cands, best));
      return best.action;
    } catch (RuntimeException e) {
      return fall(g, r);
    } finally { nanos += System.nanoTime() - t0; }
  }
  private A fall(G g, Random r) { A a = fallback.choose(g, r); reason = fallback.reason(); return a; }
  static <A> double runnerUp(List<Candidate<A>> cands, Candidate<A> best) { double v = -1e9; for (Candidate<A> c : cands) if (c != best && c.score > v) v = c.score; return v; }

  /** Scores every candidate (see the class note). Public so a game can score its own list. */
  public void score(G g, Side me, List<Candidate<A>> cands, long base) {
    int n = cands.size();
    List<List<Double>> v = new ArrayList<>(); for (int i = 0; i < n; i++) v.add(new ArrayList<>());
    List<Integer> all = new ArrayList<>(); for (int i = 0; i < n; i++) all.add(i);
    if (set.budget > 0) { halve(g, me, cands, base, all, v); return; }
    sample(g, me, cands, base, all, 0, set.samples, v);
    for (int i = 0; i < n; i++) cands.get(i).score = mean(v.get(i));
    if (set.resample > 0 && n > set.fin) {
      List<Integer> top = new ArrayList<>(all); top.sort((x, y) -> Double.compare(cands.get(y).score, cands.get(x).score));
      top = new ArrayList<>(top.subList(0, set.fin));
      sample(g, me, cands, base, top, set.samples, set.samples * set.resample, v);
      for (int i : top) cands.get(i).score = mean(v.get(i));
    }
  }
  /**
   * Successive halving (docs/ai-opponent.md, "Direction"): the rollout budget is shared out in rounds; each round gives
   * every surviving candidate the same number of new rollouts (at least {@code samples}, on common seeds continuing
   * from the last round), then keeps the better half by mean score. Rollouts go to the candidates still in contention
   * instead of being spent equally on clearly poor ones. The budget is a count of rollouts, not a time, so the same
   * Random still gives the same answer.
   */
  void halve(G g, Side me, List<Candidate<A>> cands, long base, List<Integer> alive, List<List<Double>> v) {
    int rounds = 1; for (int m = alive.size(); m > 1; m = (m + 1) / 2) rounds++;
    int perRound = Math.max(1, set.budget / Math.max(1, rounds - 1)), done = 0;
    alive = new ArrayList<>(alive);
    while (true) {
      int each = Math.max(set.samples, perRound / alive.size());
      sample(g, me, cands, base, alive, done, each, v); done += each;
      for (int i : alive) cands.get(i).score = mean(v.get(i));
      if (alive.size() <= 1) break;
      alive.sort((x, y) -> Double.compare(cands.get(y).score, cands.get(x).score));
      alive = new ArrayList<>(alive.subList(0, (alive.size() + 1) / 2));
      if (alive.size() == 1) break;
    }
    // a candidate dropped early keeps its (lower) mean; only survivors were sampled further, so the best is a survivor
    for (int i = 0; i < cands.size(); i++) if (!alive.contains(i)) cands.get(i).score = Math.min(cands.get(i).score, cands.get(alive.get(0)).score - 1e-9);
  }
  static double mean(List<Double> l) { double t = 0; int m = 0; for (double x : l) if (!Double.isNaN(x)) { t += x; m++; } return m == 0 ? -1e6 : t / m; }

  private void sample(G g, Side me, List<Candidate<A>> cands, long base, List<Integer> which, int from, int count, List<List<Double>> v) {
    double[][] r = new double[which.size()][count];
    if (set.threads > 1) {
      List<Future<?>> fs = new ArrayList<>();
      for (int j = 0; j < which.size(); j++) for (int k = 0; k < count; k++) {
        final int jj = j, kk = k, ii = which.get(j);
        fs.add(pool(set.threads).submit(() -> { r[jj][kk] = rollout(g, me, cands.get(ii).action, base + 7919L * (from + kk) + 104729L * ii); }));
      }
      for (Future<?> f : fs) try { f.get(); } catch (Exception e) { throw new RuntimeException(e); }
    } else {
      for (int j = 0; j < which.size(); j++) for (int k = 0; k < count; k++) r[j][k] = rollout(g, me, cands.get(which.get(j)).action, base + 7919L * (from + k) + 104729L * which.get(j));
    }
    for (int j = 0; j < which.size(); j++) for (int k = 0; k < count; k++) v.get(which.get(j)).add(r[j][k]);
  }

  /** One rollout: the candidate, then play to the horizon with the rollout policy, then the score; NaN when abandoned. */
  double rollout(G g, Side me, A cand, long seed) {
    Random rr = new Random(seed);
    G c = game.sample(g, me, rr);
    List<Bot<G, A>> pol = new ArrayList<>(); for (Side s : Side.values()) pol.add(game.rolloutPolicy(s));
    int turn0 = game.turn(c);
    synchronized (this) { rollouts++; }
    try { game.apply(c, game.fresh(cand)); } catch (RuntimeException e) { synchronized (this) { abandoned++; } return Double.NaN; }
    int steps = 0;
    while (!game.over(c) && steps < set.maxSteps) {
      if (game.turn(c) > turn0 + set.reply) break;
      Side s = game.toAct(c); if (s == null) break;
      A a = pol.get(s.ordinal()).choose(c, rr);
      try { game.apply(c, a); } catch (RuntimeException e) { synchronized (this) { abandoned++; } return Double.NaN; }
      steps++;
    }
    synchronized (this) { rolloutSteps += steps; }
    return game.eval(c, me);
  }

  private static final Map<Integer, ExecutorService> POOLS = new HashMap<>();
  static synchronized ExecutorService pool(int threads) {
    return POOLS.computeIfAbsent(threads, n -> Executors.newFixedThreadPool(n, rr -> { Thread t = new Thread(rr, "lookahead"); t.setDaemon(true); return t; }));
  }
}
