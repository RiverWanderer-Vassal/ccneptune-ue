package ccue.ai;

import ccue.engine.Side;
import java.util.*;

/**
 * The testing harness (first built as CCN's {@code BotMatch}): plays one game between two bots, and tallies many.
 * Every game must end within the step limit and replay identically; a bot's random fallbacks (choices whose reason is
 * "") are counted by decision kind, which shows where the bot still has no rule.
 */
public final class Match {
  private Match() {}

  /** What happened in one game. */
  public static final class Outcome {
    public boolean over, failed, replayDiffers; public Side winner; public int steps, turns; public String error = "";
    public final long[] choices = new long[2], fallbacks = new long[2];
    public final Map<String, Integer> fallbackKinds = new TreeMap<>();
  }

  /** Listens to each answer before it is applied (game-specific counts, e.g. CCN's Short Supply). */
  public interface Watcher<G, A> { void answer(G g, Side side, A action, String reason); }

  /**
   * Plays a started game to the end: each side's bot answers with its own Random. Refused answers are retried by
   * asking again (a {@link Guard} or the bot's own check turns them random); more than 200 in a row is a stall.
   * Fallbacks are counted for the sides in {@code measured}.
   */
  public static <G, A> Outcome play(Rules<G, A> rules, G g, Map<Side, Bot<G, A>> bots, Map<Side, Random> rand, int maxSteps,
                                    Set<Side> measured, Watcher<G, A> watch) {
    Outcome o = new Outcome(); int rejects = 0;
    try {
      while (!rules.over(g) && o.steps < maxSteps) {
        Side s = rules.toAct(g); if (s == null) break;
        Bot<G, A> b = bots.get(s); A a = b.choose(g, rand.get(s)); String why = b.reason();
        if (measured.contains(s)) {
          o.choices[s.ordinal()]++;
          if (why == null || why.isEmpty()) { o.fallbacks[s.ordinal()]++; o.fallbackKinds.merge(rules.decisionKind(g), 1, Integer::sum); }
        }
        if (watch != null) watch.answer(g, s, a, why);
        try { rules.apply(g, a); o.steps++; rejects = 0; } catch (RuntimeException e) { if (++rejects > 200) { o.error = "stalled: " + e; break; } }
      }
    } catch (RuntimeException e) { o.failed = true; o.error = String.valueOf(e); return o; }
    o.over = rules.over(g); o.turns = rules.turn(g);
    if (o.over) { o.winner = rules.winner(g); o.replayDiffers = !rules.replaysIdentically(g); }
    return o;
  }

  /** Many games of one bot against an opponent, the bot on each side in turn. */
  public static final class Tally {
    public int games, wins, oppWins, draws, stuck, failed, replayDiffers;
    public final int[] winsAs = new int[2], gamesAs = new int[2];
    public long choices, fallbacks; public final Map<String, Integer> fallbackKinds = new TreeMap<>();
    public final List<Integer> turnsPerSide = new ArrayList<>();
    public final List<String> problems = new ArrayList<>();

    /** Adds one game in which the measured bot sat on {@code botSide}; {@code label} names it in problem lines. */
    public void add(Outcome o, Side botSide, String label) {
      if (o.failed) { failed++; problems.add("FAILED " + label + ": " + o.error); return; }
      games++; gamesAs[botSide.ordinal()]++;
      choices += o.choices[botSide.ordinal()]; fallbacks += o.fallbacks[botSide.ordinal()];
      o.fallbackKinds.forEach((k, v) -> fallbackKinds.merge(k, v, Integer::sum));
      if (!o.over) { stuck++; problems.add("STUCK " + label + (o.error.isEmpty() ? "" : ": " + o.error)); return; }
      turnsPerSide.add(o.turns / 2);
      if (o.winner == null) draws++; else if (o.winner == botSide) { wins++; winsAs[botSide.ordinal()]++; } else oppWins++;
      if (o.replayDiffers) { replayDiffers++; problems.add("REPLAY DIFFERS " + label); }
    }
    public int medianTurns() { List<Integer> t = new ArrayList<>(turnsPerSide); Collections.sort(t); return t.isEmpty() ? 0 : t.get(t.size() / 2); }
    /** The measured bot's score: wins plus half the games with no winner, over the games played. */
    public double score() { return games == 0 ? 0 : (wins + 0.5 * draws) / games; }
    /**
     * The 95% interval of the score (Wilson). With 200 games a score of 55% reads about 48-62%: two bots of equal
     * strength land within about 7 points of 50% nineteen times in twenty, so a change needs about 200 games (100 on
     * each side) before a few points mean anything (docs/ai-opponent.md, "Measuring").
     */
    public double[] interval() { return wilson(score(), games); }
    public static double[] wilson(double p, int n) {
      if (n == 0) return new double[] { 0, 1 };
      double z = 1.96, d = 1 + z * z / n, c = (p + z * z / (2 * n)) / d, h = z * Math.sqrt(p * (1 - p) / n + z * z / (4.0 * n * n)) / d;
      return new double[] { Math.max(0, c - h), Math.min(1, c + h) };
    }
    /** BETTER (the whole interval above 50%), WORSE (below), or UNCLEAR. */
    public String verdict() { double[] i = interval(); return i[0] > 0.5 ? "BETTER" : i[1] < 0.5 ? "WORSE" : "UNCLEAR"; }
    /** The pace gate: the median turns per side is at most this (players' pace plus a margin, set by each game). */
    public boolean paceWithin(int maxMedianTurns) { return medianTurns() <= maxMedianTurns; }
    /** Stuck, failed or differing games: the run is not clean. */
    public boolean clean() { return stuck == 0 && failed == 0 && replayDiffers == 0; }
    /** One line in the style of CCN's BotMatch. */
    public String report(String bot, String opp) {
      return String.format(Locale.ROOT, "%s vs %s: %d games, bot won %d (%.0f%%; as TOP %d/%d, as BOTTOM %d/%d), %s won %d, no winner %d; " +
          "stuck %d, failed %d, replay differences %d; fallbacks %.1f%% of %d bot choices; turns per side median %d",
          bot, opp, games, wins, 100.0 * wins / Math.max(1, games), winsAs[0], gamesAs[0], winsAs[1], gamesAs[1], opp, oppWins, draws,
          stuck, failed, replayDiffers, 100.0 * fallbacks / Math.max(1, choices), choices, medianTurns())
          + String.format(Locale.ROOT, "; score %.0f%% (95%% interval %.0f-%.0f%%: %s)", 100 * score(), 100 * interval()[0], 100 * interval()[1], verdict());
    }
  }
}
