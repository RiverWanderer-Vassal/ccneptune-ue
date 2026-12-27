package ccue.ai;

import ccue.engine.Side;
import java.util.*;
import java.util.function.LongFunction;
import java.util.function.Supplier;

/**
 * The bot keeps the rules (from CCN's and Neptune's {@code BotRulesSoak}; cc-ue-core docs/seeding.md, audit of
 * 16 Nov 2026): games with the bot on one or both sides, every answer it gives applied as offered (a refused answer is
 * counted: there must be none), the game's own board invariants checked after every action, every game ending within
 * the step limit and replaying identically. Game-neutral: the game supplies its {@link Rules}, a started game for a
 * seed, its bot, and its invariants.
 */
public final class RulesSoak<G, A> {
  /** The game's board invariants after an action: problems found, or an empty list (e.g. one unit per hex, nothing on
   *  impassable ground, only ordered units battle). */
  public interface Invariants<G> { List<String> check(G g); }

  public static final class Report {
    public int games, stuck, failed, replayDiffers, invariantBreaks; public long answers, refused;
    public final Map<String, Integer> refusedKinds = new TreeMap<>();
    public final List<String> notes = new ArrayList<>();
    public boolean clean() { return refused == 0 && stuck == 0 && failed == 0 && replayDiffers == 0 && invariantBreaks == 0; }
    @Override public String toString() {
      return String.format("%d games, %d bot answers: refused %d %s, invariant breaks %d, stuck %d, failed %d, replay differences %d",
          games, answers, refused, refusedKinds, invariantBreaks, stuck, failed, replayDiffers);
    }
  }

  /** Who plays each side in a game: the bot on both, or the bot against the game's random player. */
  public enum Pairing { BOT_BOT, BOT_RANDOM, RANDOM_BOT }

  final Rules<G, A> rules; final LongFunction<G> start; final Supplier<Bot<G, A>> bot; final Invariants<G> inv; final int maxSteps;
  /** Notes printed for the first problems only. */
  public int noteLimit = 10;

  public RulesSoak(Rules<G, A> rules, LongFunction<G> startedGameForSeed, Supplier<Bot<G, A>> bot, Invariants<G> invariants, int maxSteps) {
    this.rules = rules; this.start = startedGameForSeed; this.bot = bot; this.inv = invariants; this.maxSteps = maxSteps;
  }

  /** Plays n games for each pairing, adding to report; label names the scenario in notes. */
  public Report run(String label, int n, Report report) {
    for (Pairing p : Pairing.values()) for (int i = 0; i < n; i++) play(label, p, 31L * i + p.ordinal() * 1_000_003L + label.hashCode(), report);
    return report;
  }

  void note(Report r, String s) { if (r.notes.size() < noteLimit) r.notes.add(s); }

  void play(String label, Pairing p, long seed, Report r) {
    G g;
    try { g = start.apply(seed); } catch (RuntimeException e) { r.failed++; note(r, "CANNOT START " + label + ": " + e); return; }
    Bot<G, A> top = bot.get(), bottom = bot.get();
    Random rt = new Random(seed * 7 + 1), rb = new Random(seed * 13 + 2);
    int steps = 0, again = 0;
    try {
      while (!rules.over(g) && steps < maxSteps) {
        Side s = rules.toAct(g); if (s == null) break;
        boolean isBot = p == Pairing.BOT_BOT || (p == Pairing.BOT_RANDOM ? s == Side.TOP : s == Side.BOTTOM);
        Random rr = s == Side.TOP ? rt : rb;
        A act = isBot ? (s == Side.TOP ? top : bottom).choose(g, rr) : rules.random(g, rr);
        if (isBot) r.answers++;
        String kind = rules.decisionKind(g);
        try { rules.apply(g, act); steps++; again = 0; }
        catch (RuntimeException e) {
          if (isBot) { r.refused++; r.refusedKinds.merge(kind, 1, Integer::sum); note(r, "REFUSED " + label + " " + p + " seed " + seed + " " + kind + ": " + e.getMessage()); }
          if (++again > 200) break;
          continue;
        }
        if (inv != null) { List<String> bad = inv.check(g); if (!bad.isEmpty()) { r.invariantBreaks++; note(r, "INVARIANT " + label + " " + p + " seed " + seed + " step " + steps + ": " + bad); } }
      }
    } catch (RuntimeException e) { r.failed++; note(r, "FAILED " + label + " " + p + " seed " + seed + ": " + e); return; }
    r.games++;
    if (!rules.over(g)) { r.stuck++; note(r, "STUCK " + label + " " + p + " seed " + seed); return; }
    if (!rules.replaysIdentically(g)) { r.replayDiffers++; note(r, "REPLAY DIFFERS " + label + " " + p + " seed " + seed); }
  }
}
